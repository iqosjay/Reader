#include "channel.h"

#include <sys/epoll.h>

#include <utility>

#include "epoll.h"

namespace roy {

channel::channel(const std::shared_ptr<epoll>& poller, int fd) : poller_(poller), fd_(fd) {}

channel::~channel() {
  if (const auto poller = poller_.lock(); registered_ && nullptr != poller) {
    poller->remove_channel(fd_);
  }
}

bool channel::update(uint32_t events) {
  const auto poller = poller_.lock();
  if (nullptr == poller || !poller->update_channel(this, fd_, events, registered_)) {
    return false;
  }
  registered_ = true;
  return true;
}

void channel::set_read_callback(callback handler) {
  read_ = std::move(handler);
}

void channel::set_write_callback(callback handler) {
  write_ = std::move(handler);
}

void channel::set_hup_callback(callback handler) {
  hangup_ = std::move(handler);
}

void channel::handle_event(uint32_t events) const {
  if (0 != (EPOLLIN & events) && read_) {
    read_();
  }
  if (0 != (EPOLLOUT & events) && write_) {
    write_();
  }
  if (0 != ((EPOLLERR | EPOLLHUP) & events) && hangup_) {
    hangup_();
  }
}

} // namespace roy
