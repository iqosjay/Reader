#include "event_looper.h"

#include <sys/eventfd.h>
#include <unistd.h>

#include <cerrno>
#include <cstdint>
#include <utility>

namespace roy {
namespace {

constexpr int kPollTimeoutMs = 1000;

} // namespace

event_looper::event_looper() : poller_(std::make_shared<epoll>()), fd_wakeup_(eventfd(0, EFD_CLOEXEC | EFD_NONBLOCK)) {
  if (0 <= fd_wakeup_) {
    wakeup_ = std::make_unique<channel>(poller_, fd_wakeup_);
    wakeup_->set_read_callback([this]() {
      drain();
    });
    if (!wakeup_->update(EPOLLIN)) {
      wakeup_.reset();
    }
  }
}

event_looper::~event_looper() {
  wakeup_.reset();
  if (0 <= fd_wakeup_) {
    close(fd_wakeup_);
  }
}

std::shared_ptr<epoll> event_looper::get_epoll() const {
  return poller_;
}

bool event_looper::start(const task& after_dispatch) {
  if (nullptr == wakeup_) {
    return false;
  }
  for (;;) {
    if (stopped_.load()) {
      return true;
    }
    if (!poller_->wait(kPollTimeoutMs)) {
      return false;
    }
    after_dispatch();
  }
}

void event_looper::wake() {
  const uint64_t value = 1;
  for (;;) {
    if (0 <= write(fd_wakeup_, &value, sizeof(value)) || EINTR != errno) {
      return;
    }
  }
}

void event_looper::stop() {
  stopped_.store(true);
  wake();
}

void event_looper::post(task action) {
  {
    const std::lock_guard<std::mutex> guard(mutex_);
    pending_.push_back(std::move(action));
  }
  wake();
}

void event_looper::drain() {
  uint64_t value;
  for (;;) {
    if (0 <= read(fd_wakeup_, &value, sizeof(value)) || EINTR != errno) {
      break;
    }
  }
  std::vector<task> actions;
  {
    const std::lock_guard<std::mutex> guard(mutex_);
    actions.swap(pending_);
  }
  for (const auto& action : actions) {
    action();
  }
}

} // namespace roy
