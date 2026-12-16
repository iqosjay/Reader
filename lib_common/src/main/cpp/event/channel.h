#pragma once

#include <cstdint>
#include <functional>
#include <memory>

namespace roy {

class epoll;

class channel {
 public:
  using callback = std::function<void()>;

  channel(const std::shared_ptr<epoll>& poller, int fd);
  ~channel();

  channel(const channel&) = delete;
  channel& operator=(const channel&) = delete;

  bool update(uint32_t events);
  void handle_event(uint32_t events) const;
  void set_read_callback(callback handler);
  void set_write_callback(callback handler);
  void set_hup_callback(callback handler);

 private:
  std::weak_ptr<epoll> poller_;  // 通道不延长轮询器的生命周期
  const int fd_;                 // 描述符由事件源关闭
  bool registered_ = false;      // 区分首次注册与修改
  callback read_;                // 读就绪
  callback write_;               // 写就绪
  callback hangup_;              // 对端断开或套接字错误
};

} // namespace roy
