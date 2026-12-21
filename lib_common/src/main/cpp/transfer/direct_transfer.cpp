#include "direct_transfer.h"

#include <arpa/inet.h>
#include <fcntl.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <unistd.h>

#include <algorithm>
#include <cerrno>
#include <cstring>
#include <utility>

#include <android/multinetwork.h>

namespace roy {
namespace {

using clock_type = std::chrono::steady_clock;
constexpr auto kCodeLifetime = std::chrono::seconds(120);
constexpr auto kHandshakeTimeout = std::chrono::seconds(8);
constexpr auto kIdleTimeout = std::chrono::seconds(20);
constexpr int kMaxPending = 6;
constexpr int64_t kFileLimit = 512LL * 1024 * 1024;
constexpr size_t kNameLimit = 1024;
constexpr size_t kBlock = 64 * 1024;
constexpr size_t kTransferBudget = 4 * kBlock;
constexpr size_t kPrefix = sizeof(uint32_t);
constexpr size_t kOverhead = 12 + 16;  // JCA 返回的随机 IV 和认证标签
constexpr int kRequest = -1;
constexpr int kName = 0;
constexpr int kReceipt = -2;
constexpr std::string_view kVersion = "Reader/1:";
constexpr std::string_view kReceived = "OK";
constexpr int kSuccess = 1;
constexpr int kExpired = 2;

class socket_handle {
 public:
  explicit socket_handle(int fd) : fd_(fd) {}
  socket_handle(socket_handle&& other) noexcept : fd_(std::exchange(other.fd_, -1)) {}
  ~socket_handle() {
    if (0 <= fd_) {
      close(fd_);
    }
  }

  [[nodiscard]] int get() const {
    return fd_;
  }

 private:
  int fd_;  // 只允许转移所有权，避免错误路径重复关闭
};

bool is_private(in_addr address) {
  const auto value = ntohl(address.s_addr);
  return 10 == (value >> 24) || 0xac1 == (value >> 20) || 0xc0a8 == (value >> 16);
}

bool parse_address(const std::string& value, sockaddr_in& address) {
  address.sin_family = AF_INET;
  return std::string::npos == value.find('\0') && 1 == inet_pton(AF_INET, value.c_str(), &address.sin_addr) && is_private(address.sin_addr);
}

bool valid_file(int file, int64_t size, bool sender) {
  struct stat info{};
  const int flags = fcntl(file, F_GETFL);
  if (0 > flags || 0 != fstat(file, &info) || !S_ISREG(info.st_mode)) {
    return false;
  }
  if (sender) {
    return O_WRONLY != (flags & O_ACCMODE) && size == info.st_size;
  }
  return O_RDONLY != (flags & O_ACCMODE) && 0 == (flags & O_APPEND) && 0 == info.st_size;
}

bool transfer_block(int file, int64_t offset, std::string& data, bool sender) {
  for (size_t done = 0; done < data.size();) {
    auto* bytes = data.data() + done;
    const size_t size = data.size() - done;
    const auto position = static_cast<off_t>(offset + static_cast<int64_t>(done));
    const auto count = sender ? pread(file, bytes, size, position) : pwrite(file, bytes, size, position);
    if (0 > count && EINTR == errno) {
      continue;
    }
    if (0 >= count) {
      return false;
    }
    done += static_cast<size_t>(count);
  }
  return true;
}

} // namespace

struct direct_transfer::connection {
  socket_handle socket_;                                                     // channel 先注销，随后才关闭 fd
  channel events_;                                                           // 按帧切换读写就绪事件
  clock_type::time_point deadline_ = clock_type::now() + kHandshakeTimeout;  // 握手期间不因零碎流量续期
  int sequence_ = kRequest;                                                  // 两端独立推导并认证序号，不信任对端传入的序号
  bool connecting_ = false;                                                  // 非阻塞 connect 需通过 SO_ERROR 确认
  bool failed_ = false;                                                      // 留待本轮分发结束后回收
  std::string frame_;                                                        // 网络字节序长度前缀和密文
  size_t offset_ = 0;                                                        // 处理半包和套接字短写

  connection(socket_handle socket, const std::shared_ptr<epoll>& poller) : socket_(std::move(socket)), events_(poller, socket_.get()) {}

  [[nodiscard]] bool writing(bool sender) const {
    // 文件名和各内容块由发送端写，请求和收据方向相反。
    return sender == (kName <= sequence_);
  }
};

direct_transfer::direct_transfer() = default;
direct_transfer::~direct_transfer() = default;

bool direct_transfer::open(
  uint64_t network,
  const std::string& local,
  const std::string& remote,
  int port,
  int file,
  int64_t size,
  std::string name
) {
  sockaddr_in address{};
  sockaddr_in destination{};
  sender_ = remote.empty();
  if (!parse_address(local, address) || 0 >= size || kFileLimit < size || !valid_file(file, size, sender_)) {
    return false;
  }
  if (sender_) {
    if (0 != port || name.empty() || kNameLimit < name.size()) {
      return false;
    }
  } else {
    if (NETWORK_UNSPECIFIED == network || !parse_address(remote, destination) || 0 >= port || 65535 < port || !name.empty()) {
      return false;
    }
    destination.sin_port = htons(static_cast<uint16_t>(port));
  }
  socket_handle socket_local(socket(AF_INET, SOCK_STREAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0));
  const int fd = socket_local.get();
  // 本地热点的创建端可能没有 Network 句柄，仍须绑定已校验的热点私网地址。接收端必须使用连接热点的 Network。
  if (0 > fd || (NETWORK_UNSPECIFIED != network && 0 != android_setsocknetwork(network, fd))) {
    return false;
  }
  socklen_t length = sizeof(address);
  auto* addr = reinterpret_cast<sockaddr*>(&address);
  if (0 != bind(fd, addr, length) || 0 != getsockname(fd, addr, &length)) {
    return false;
  }
  fd_book_ = file;
  size_ = size;
  name_ = std::move(name);
  request_ = std::string(kVersion) + std::to_string(size);
  port_ = ntohs(address.sin_port);
  if (sender_) {
    if (0 != listen(fd, kMaxPending)) {
      return false;
    }
    expires_ = clock_type::now() + kCodeLifetime;
    listener_ = std::make_unique<connection>(std::move(socket_local), loop_.get_epoll());
    listener_->events_.set_read_callback([this]() {
      accept_clients();
    });
    listener_->events_.set_hup_callback([this]() {
      stop();
    });
    return listener_->events_.update(EPOLLIN);
  }

  if (0 != connect(fd, reinterpret_cast<sockaddr*>(&destination), sizeof(destination)) && EINPROGRESS != errno) {
    return false;
  }
  active_ = &peers_.emplace_back(std::move(socket_local), loop_.get_epoll());
  active_->connecting_ = true;
  return watch(*active_);
}

int direct_transfer::port() const {
  return port_;
}

int direct_transfer::run(direct_callbacks& callbacks) {
  callbacks_ = &callbacks;
  const bool ok = loop_.start([this]() {
    reap();
  });
  callbacks_ = nullptr;
  return ok && !cancelled_.load() ? result_ : 0;
}

void direct_transfer::stop() {
  cancelled_.store(true);
  loop_.stop();
}

void direct_transfer::accept_clients() {
  // 允许几个客户端同时握手，避免第一个空连接占用整个二维码有效期。
  for (int i = 0; kMaxPending > i && nullptr == active_; ++i) {
    sockaddr_in address{};
    socklen_t length = sizeof(address);
    socket_handle accepted(accept4(listener_->socket_.get(), reinterpret_cast<sockaddr*>(&address), &length, SOCK_NONBLOCK | SOCK_CLOEXEC));
    if (0 > accepted.get()) {
      if (EINTR != errno && EAGAIN != errno && EWOULDBLOCK != errno && ECONNABORTED != errno) {
        stop();
      }
      return;
    }
    if (kMaxPending <= peers_.size() || !is_private(address.sin_addr)) {
      continue;
    }
    auto& peer = peers_.emplace_back(std::move(accepted), loop_.get_epoll());
    peer.failed_ = !watch(peer);
  }
}

bool direct_transfer::watch(connection& peer) {
  const auto ready = [this, &peer]() {
    exchange(peer);
  };
  peer.events_.set_read_callback(ready);
  peer.events_.set_write_callback(ready);
  peer.events_.set_hup_callback([&peer]() {
    peer.failed_ = true;
  });
  if (peer.connecting_) {
    return peer.events_.update(EPOLLOUT);
  }
  return prepare_frame(peer);
}

size_t direct_transfer::payload_size(int sequence) const {
  switch (sequence) {
    case kRequest:
      return request_.size();
    case kName:
      return sender_ ? name_.size() : kNameLimit;
    case kReceipt:
      return kReceived.size();
    default:
      return std::min(kBlock, static_cast<size_t>(size_ - transferred_));
  }
}

bool direct_transfer::prepare_frame(connection& peer) {
  peer.offset_ = 0;
  peer.frame_.resize(kPrefix);
  if (!peer.writing(sender_)) {
    return peer.events_.update(EPOLLIN);
  }
  std::string plain;
  switch (peer.sequence_) {
    case kRequest:
      plain = request_;
      break;
    case kName:
      plain = name_;
      break;
    case kReceipt:
      plain = kReceived;
      break;
    default:
      plain.resize(payload_size(peer.sequence_));
      if (!transfer_block(fd_book_, transferred_, plain, true)) {
        return false;
      }
      break;
  }
  const auto encrypted = callbacks_->transform_(peer.sequence_, plain, true);
  if (plain.size() + kOverhead != encrypted.size()) {
    return false;
  }
  const auto length = htonl(static_cast<uint32_t>(encrypted.size()));
  std::memcpy(peer.frame_.data(), &length, kPrefix);
  peer.frame_.append(encrypted);
  return peer.events_.update(EPOLLOUT);
}

bool direct_transfer::finish_frame(connection& peer) {
  if (!peer.writing(sender_)) {
    if (kPrefix == peer.frame_.size()) {
      // 除文件名以外，所有帧都由本地状态精确限定长度，再按需扩容。
      uint32_t header = 0;
      std::memcpy(&header, peer.frame_.data(), kPrefix);
      const size_t length = ntohl(header);
      const size_t limit = payload_size(peer.sequence_) + kOverhead;
      if (kOverhead >= length || limit < length || (kName != peer.sequence_ && length != limit)) {
        return false;
      }
      peer.frame_.resize(kPrefix + length);
      return true;
    }
    const auto encrypted = std::string_view(peer.frame_).substr(kPrefix);
    auto plain = callbacks_->transform_(peer.sequence_, encrypted, false);
    if (plain.size() + kOverhead != encrypted.size()) {
      return false;
    }
    switch (peer.sequence_) {
      case kRequest:
        if (request_ != plain || clock_type::now() >= expires_) {
          return false;
        }
        active_ = &peer;
        callbacks_->progress_(0);
        break;
      case kName:
        if (!callbacks_->accept_name_(plain)) {
          return false;
        }
        callbacks_->progress_(0);
        break;
      case kReceipt:
        if (kReceived != std::string_view(plain)) {
          return false;
        }
        break;
      default:
        if (!transfer_block(fd_book_, transferred_, plain, false)) {
          return false;
        }
        break;
    }
  }
  if (kReceipt == peer.sequence_) {
    result_ = kSuccess;
    loop_.stop();
    return true;
  }
  if (kName < peer.sequence_) {
    const int64_t before = transferred_;
    transferred_ += static_cast<int64_t>(payload_size(peer.sequence_));
    if (before * 100 / size_ != transferred_ * 100 / size_) {
      callbacks_->progress_(transferred_);
    }
  }
  ++peer.sequence_;
  if (size_ == transferred_) {
    peer.sequence_ = kReceipt;
  }
  peer.deadline_ = clock_type::now() + kIdleTimeout;
  return prepare_frame(peer);
}

void direct_transfer::exchange(connection& peer) {
  if (peer.failed_ || (nullptr != active_ && active_ != &peer) || clock_type::now() >= peer.deadline_) {
    return;
  }
  const int fd = peer.socket_.get();
  if (peer.connecting_) {
    int error = 0;
    socklen_t length = sizeof(error);
    peer.connecting_ = false;
    if (0 != getsockopt(fd, SOL_SOCKET, SO_ERROR, &error, &length) || 0 != error || !prepare_frame(peer)) {
      peer.failed_ = true;
      return;
    }
  }

  // 每轮限制读写量，让取消和超时事件有机会及时执行。
  for (size_t bytes = 0; kTransferBudget > bytes && !cancelled_.load() && 0 == result_;) {
    auto* data = peer.frame_.data() + peer.offset_;
    const size_t remaining = peer.frame_.size() - peer.offset_;
    const auto count = peer.writing(sender_) ? send(fd, data, remaining, MSG_NOSIGNAL) : recv(fd, data, remaining, 0);
    if (0 > count && EINTR == errno) {
      continue;
    }
    if (0 > count && (EAGAIN == errno || EWOULDBLOCK == errno)) {
      return;
    }
    if (0 >= count) {
      peer.failed_ = true;
      return;
    }
    if (kRequest != peer.sequence_) {
      peer.deadline_ = clock_type::now() + kIdleTimeout;
    }
    const auto transferred = static_cast<size_t>(count);
    bytes += transferred;
    peer.offset_ += transferred;
    if (peer.offset_ == peer.frame_.size() && !finish_frame(peer)) {
      peer.failed_ = true;
      return;
    }
  }
}

void direct_transfer::reap() {
  const auto now = clock_type::now();
  if (nullptr != active_) {
    listener_.reset();
    if (active_->failed_ || now >= active_->deadline_) {
      loop_.stop();
    }
  } else if (now >= expires_) {
    result_ = kExpired;
    loop_.stop();
  }
  peers_.remove_if([this, now](const connection& peer) {
    // 已选中连接时只保留该连接；未选中时允许扫描者在错误握手后重试。
    return nullptr != active_ ? &peer != active_ : peer.failed_ || now >= peer.deadline_;
  });
}

} // namespace roy
