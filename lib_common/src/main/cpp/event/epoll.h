#pragma once

#include <sys/epoll.h>

#include <array>
#include <cstdint>

namespace roy {

class channel;

class epoll {
 public:
  epoll();
  ~epoll();

  epoll(const epoll&) = delete;
  epoll& operator=(const epoll&) = delete;

  bool update_channel(channel* source, int fd, uint32_t mask, bool registered) const;
  void remove_channel(int fd) const;
  bool wait(int timeout);

 private:
  const int fd_;                          // 当前事件循环的内核轮询实例
  std::array<epoll_event, 64> events_{};  // 每次等待复用同一批事件空间
};

} // namespace roy
