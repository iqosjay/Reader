#pragma once

#include <atomic>
#include <functional>
#include <memory>
#include <mutex>
#include <vector>

#include "channel.h"
#include "epoll.h"

namespace roy {

class event_looper {
 public:
  using task = std::function<void()>;

  event_looper();
  ~event_looper();

  event_looper(const event_looper&) = delete;
  event_looper& operator=(const event_looper&) = delete;

  [[nodiscard]] std::shared_ptr<epoll> get_epoll() const;
  bool start(const task& after_dispatch);
  void post(task action);
  void stop();

 private:
  void wake();
  void drain();

  std::shared_ptr<epoll> poller_;     // 所有事件源使用同一个 epoll 实例
  int fd_wakeup_;                     // 从其它线程唤醒 epoll_wait
  std::unique_ptr<channel> wakeup_;   // 将停止请求和异步结果纳入事件循环
  std::atomic<bool> stopped_{false};  // 启动前也允许请求停止
  std::mutex mutex_;                  // 只保护任务队列，不包围回调
  std::vector<task> pending_;         // 跨线程提交的待处理任务
};

} // namespace roy
