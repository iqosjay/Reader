#include "epoll.h"

#include <unistd.h>

#include <cerrno>

#include "channel.h"

namespace roy {

epoll::epoll() : fd_(epoll_create1(EPOLL_CLOEXEC)) {}

epoll::~epoll() {
  if (0 <= fd_) {
    close(fd_);
  }
}

bool epoll::update_channel(channel* source, int fd, uint32_t mask, bool registered) const {
  epoll_event event{};
  event.data.ptr = source;
  event.events = mask;
  return 0 == epoll_ctl(fd_, registered ? EPOLL_CTL_MOD : EPOLL_CTL_ADD, fd, &event);
}

void epoll::remove_channel(int fd) const {
  epoll_ctl(fd_, EPOLL_CTL_DEL, fd, nullptr);
}

bool epoll::wait(int timeout) {
  const int count = epoll_wait(fd_, events_.data(), static_cast<int>(events_.size()), timeout);
  if (0 > count) {
    return EINTR == errno;
  }
  // 事件源在整批分发结束后统一回收，避免后续事件引用已销毁的通道。
  for (int i = 0; i < count; ++i) {
    const auto* current = static_cast<const channel*>(events_[i].data.ptr);
    current->handle_event(events_[i].events);
  }
  return true;
}

} // namespace roy
