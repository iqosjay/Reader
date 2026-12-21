#include "transfer_server.h"

#include <arpa/inet.h>
#include <fcntl.h>
#include <sys/socket.h>
#include <sys/statvfs.h>
#include <unistd.h>

#include <cerrno>
#include <chrono>
#include <cstddef>
#include <cstdlib>
#include <utility>

#include <android/multinetwork.h>

#include "http_request.h"

namespace roy {
namespace {

using clock_type = std::chrono::steady_clock;
constexpr size_t kMaximumPeers = 12;
constexpr size_t kHeaderLimit = 16384;
constexpr size_t kReadBudget = 256 * 1024;
constexpr size_t kBlock = 32 * 1024;
constexpr auto kIdleTimeout = std::chrono::seconds(15);
constexpr auto kImportTimeout = std::chrono::minutes(10);
constexpr int kAuthorized = 2;
constexpr std::string_view kHeaderTerminator = "\r\n\r\n";

constexpr std::string_view kOk = "200 OK";
constexpr std::string_view kBadRequest = "400 Bad Request";
constexpr std::string_view kForbidden = "403 Forbidden";
constexpr std::string_view kUnprocessableContent = "422 Unprocessable Content";
constexpr std::string_view kHeadersTooLarge = "431 Request Header Fields Too Large";
constexpr std::string_view kInternalError = "500 Internal Server Error";
constexpr std::string_view kUnavailable = "503 Service Unavailable";
constexpr std::string_view kInsufficientStorage = "507 Insufficient Storage";

constexpr std::string_view kPlainText = "text/plain";
constexpr std::string_view kHtml = "text/html";
constexpr std::string_view kJson = "application/json";

enum class phase {
  kHeader,
  kReceiving,
  kImporting,
  kReply,
  kClosed
};

enum message : size_t {
  kPage,
  kInvalid,
  kDenied,
  kImported,
  kDuplicate,
  kFailed
};

} // namespace

struct transfer_server::connection {
  const int64_t id_;                                 // 每个请求的唯一标识
  const int fd_;                                     // 非阻塞客户端套接字
  int fd_upload_ = -1;                               // 无目录项的临时上传文件
  std::unique_ptr<channel> channel_;                 // 在关闭套接字前注销
  phase phase_ = phase::kHeader;                     // HTTP 单次请求的处理阶段
  std::string buffer_;                               // 请求头或待写入的响应
  std::string session_;                              // 切换浏览器时令未完成的上传失效
  std::string name_;                                 // 浏览器编码后的文件名
  uint64_t remaining_ = 0;                           // 尚待写入的正文长度
  size_t sent_ = 0;                                  // 非阻塞短写的恢复位置
  clock_type::time_point last_ = clock_type::now();  // 空闲检测使用单调时钟

  connection(int64_t id, int fd, const std::shared_ptr<epoll>& poller) : id_(id), fd_(fd), channel_(std::make_unique<channel>(poller, fd)) {}

  ~connection() {
    channel_.reset();
    if (0 <= fd_upload_) {
      close(fd_upload_);
    }
    close(fd_);
  }

  void reply(std::string_view status, std::string_view body, std::string_view type = kPlainText) {
    buffer_ = "HTTP/1.1 ";
    buffer_.append(status).append("\r\nContent-Type: ").append(type).append("; charset=utf-8\r\nContent-Length: ");
    buffer_.append(std::to_string(body.size())).append("\r\nCache-Control: no-store\r\nConnection: close\r\nX-Frame-Options: DENY\r\n\r\n").append(body);
    last_ = clock_type::now();
    phase_ = channel_->update(EPOLLOUT) ? phase::kReply : phase::kClosed;
  }
};

transfer_server::transfer_server(std::string directory, resources strings) : directory_(std::move(directory)), strings_(std::move(strings)) {}

transfer_server::~transfer_server() {
  peers_.clear();
  listener_.reset();
  if (0 <= fd_listen_) {
    close(fd_listen_);
  }
}

bool transfer_server::listen_on(uint64_t network, const std::string& address) {
  sockaddr_in local{};
  local.sin_family = AF_INET;
  if (NETWORK_UNSPECIFIED == network || 1 != inet_pton(AF_INET, address.c_str(), &local.sin_addr) || INADDR_ANY == local.sin_addr.s_addr) {
    return false;
  }
  fd_listen_ = socket(AF_INET, SOCK_STREAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0);
  // 只为传书套接字选择 Wi-Fi，避免默认网络切换时响应走错接口。
  if (0 > fd_listen_ || 0 != android_setsocknetwork(network, fd_listen_)) {
    return false;
  }
  socklen_t length = sizeof(local);
  auto* addr = reinterpret_cast<sockaddr*>(&local);
  if (0 != bind(fd_listen_, addr, length) || 0 != listen(fd_listen_, static_cast<int>(kMaximumPeers)) || 0 != getsockname(fd_listen_, addr, &length)) {
    return false;
  }
  port_ = ntohs(local.sin_port);
  host_ = address + ":" + std::to_string(port_);
  listener_ = std::make_unique<channel>(loop_.get_epoll(), fd_listen_);
  listener_->set_read_callback([this]() {
    accept_clients();
  });
  listener_->set_hup_callback([this]() {
    stop();
  });
  return listener_->update(EPOLLIN);
}

int transfer_server::port() const {
  return port_;
}

bool transfer_server::run(transfer_callbacks& callbacks) {
  callbacks_ = &callbacks;
  const bool ok = loop_.start([this]() {
    reap();
  });
  callbacks_ = nullptr;
  return ok;
}

void transfer_server::stop() {
  loop_.stop();
}

void transfer_server::complete(int64_t id, int result) {
  loop_.post([this, id, result]() {
    const auto it = peers_.find(id);
    if (peers_.end() == it || phase::kImporting != it->second->phase_) {
      return;
    }
    if (0 > result) {
      it->second->reply(kUnprocessableContent, strings_[kFailed]);
    } else {
      it->second->reply(kOk, strings_[0 == result ? kDuplicate : kImported]);
    }
  });
}

void transfer_server::accept_clients() {
  for (size_t i = 0; kMaximumPeers > i; ++i) {
    const int fd = accept4(fd_listen_, nullptr, nullptr, SOCK_CLOEXEC | SOCK_NONBLOCK);
    if (0 > fd) {
      if (EINTR == errno) {
        continue;
      }
      return;
    }
    if (kMaximumPeers <= peers_.size()) {
      close(fd);
      continue;
    }
    auto peer = std::make_unique<connection>(++id_next_, fd, loop_.get_epoll());
    auto* client = peer.get();
    client->channel_->set_read_callback([this, client]() {
      read_client(*client);
    });
    client->channel_->set_write_callback([this, client]() {
      write_client(*client);
    });
    client->channel_->set_hup_callback([client]() {
      client->phase_ = phase::kClosed;
    });
    if (client->channel_->update(EPOLLIN)) {
      peers_.emplace(id_next_, std::move(peer));
    }
  }
}

void transfer_server::read_client(connection& client) {
  char block[kBlock];
  // 限制单个连接每轮的处理量，避免大文件阻塞其它浏览器的扫码确认。
  for (size_t bytes = 0; kReadBudget > bytes && (phase::kHeader == client.phase_ || phase::kReceiving == client.phase_);) {
    const auto size = recv(client.fd_, block, sizeof(block), 0);
    if (0 > size && EINTR == errno) {
      continue;
    }
    if (0 > size && (EAGAIN == errno || EWOULDBLOCK == errno)) {
      return;
    }
    if (0 >= size) {
      client.phase_ = phase::kClosed;
      return;
    }
    client.last_ = clock_type::now();
    const std::string_view chunk(block, static_cast<size_t>(size));
    bytes += chunk.size();
    if (phase::kReceiving == client.phase_) {
      receive_body(client, chunk);
      continue;
    }
    client.buffer_.append(chunk);
    const auto end = client.buffer_.find(kHeaderTerminator);
    if (std::string::npos == end && kHeaderLimit >= client.buffer_.size()) {
      continue;
    }
    if (std::string::npos == end || kHeaderLimit < end + kHeaderTerminator.size()) {
      client.reply(kHeadersTooLarge, strings_[kInvalid]);
      return;
    }
    const std::string data = std::move(client.buffer_);
    const std::string_view packet(data);
    const auto offset_body = end + kHeaderTerminator.size();
    handle_header(client, packet.substr(0, offset_body));
    if (phase::kReceiving == client.phase_) {
      receive_body(client, packet.substr(offset_body));
    }
  }
}

void transfer_server::handle_header(connection& client, std::string_view header) {
  const auto request = http_request::parse(header, host_);
  if (!request.has_value()) {
    client.reply(kBadRequest, strings_[kInvalid]);
    return;
  }
  if (route::kHome == request->route_) {
    client.reply(kOk, strings_[kPage], kHtml);
    return;
  }
  if (route::kPair == request->route_) {
    const auto body = callbacks_->pair_();
    if (body.empty()) {
      client.reply(kUnavailable, strings_[kFailed]);
    } else {
      client.reply(kOk, body, kJson);
    }
    return;
  }
  const int status = callbacks_->status_(request->session_);
  if (route::kStatus == request->route_) {
    client.reply(kOk, std::to_string(status));
    return;
  }
  if (kAuthorized != status) {
    client.reply(kForbidden, strings_[kDenied]);
    return;
  }
  struct statvfs space{};
  if (0 != statvfs(directory_.c_str(), &space) || 4 * request->length_ > static_cast<uint64_t>(space.f_bavail) * space.f_frsize) {
    client.reply(kInsufficientStorage, strings_[kInvalid]);
    return;
  }
  std::string path = directory_ + "/upload-XXXXXX";
  client.fd_upload_ = mkstemp(path.data());
  if (0 > client.fd_upload_ || 0 != unlink(path.c_str())) {
    client.reply(kInternalError, strings_[kFailed]);
    return;
  }
  fcntl(client.fd_upload_, F_SETFD, FD_CLOEXEC);
  client.remaining_ = request->length_;
  client.name_ = request->filename_;
  client.session_ = request->session_;
  client.phase_ = phase::kReceiving;
}

void transfer_server::receive_body(connection& client, std::string_view data) {
  if (data.size() > client.remaining_) {
    client.reply(kBadRequest, strings_[kInvalid]);
    return;
  }
  for (; !data.empty();) {
    const auto written = write(client.fd_upload_, data.data(), data.size());
    if (0 > written && EINTR == errno) {
      continue;
    }
    if (0 >= written) {
      client.reply(kInsufficientStorage, strings_[kFailed]);
      return;
    }
    const auto bytes = static_cast<size_t>(written);
    client.remaining_ -= bytes;
    data.remove_prefix(bytes);
  }
  if (0 == client.remaining_) {
    if (kAuthorized != callbacks_->status_(client.session_)) {
      client.reply(kForbidden, strings_[kDenied]);
      return;
    }
    client.phase_ = phase::kImporting;
    if (!client.channel_->update(0) || 0 != lseek(client.fd_upload_, 0, SEEK_SET) || !callbacks_->save_(client.id_, client.fd_upload_, client.name_)) {
      client.reply(kInternalError, strings_[kFailed]);
    }
    close(client.fd_upload_);
    client.fd_upload_ = -1;
  }
}

void transfer_server::write_client(connection& client) {
  if (phase::kReply != client.phase_) {
    return;
  }
  const auto sent = send(client.fd_, client.buffer_.data() + client.sent_, client.buffer_.size() - client.sent_, MSG_NOSIGNAL);
  if (0 > sent && (EINTR == errno || EAGAIN == errno || EWOULDBLOCK == errno)) {
    return;
  }
  if (0 >= sent) {
    client.phase_ = phase::kClosed;
    return;
  }
  client.sent_ += static_cast<size_t>(sent);
  client.last_ = clock_type::now();
  if (client.sent_ == client.buffer_.size()) {
    client.phase_ = phase::kClosed;
  }
}

void transfer_server::reap() {
  const auto now = clock_type::now();
  for (auto it = peers_.begin(); it != peers_.end();) {
    const auto& client = *it->second;
    const auto timeout = phase::kImporting == client.phase_ ? kImportTimeout : kIdleTimeout;
    if (phase::kClosed == client.phase_ || now - client.last_ > timeout) {
      it = peers_.erase(it);
    } else {
      ++it;
    }
  }
}

} // namespace roy
