#pragma once

#include <atomic>
#include <chrono>
#include <cstddef>
#include <cstdint>
#include <functional>
#include <list>
#include <memory>
#include <string>
#include <string_view>

#include "../event/event_looper.h"

namespace roy {

struct direct_callbacks {
  std::function<std::string(int, std::string_view, bool)> transform_;  // 密钥只在 Java 层使用，空结果表示认证失败
  std::function<bool(std::string_view)> accept_name_;                  // 接收端先验证原文件名，再接收文件内容
  std::function<void(int64_t)> progress_;                              // 已通过认证的连接才会上报进度
};

class direct_transfer {
 public:
  direct_transfer();
  ~direct_transfer();

  bool open(
    uint64_t network,
    const std::string& local,
    const std::string& remote,
    int port,
    int file,
    int64_t size,
    std::string name
  );
  [[nodiscard]] int port() const;
  int run(direct_callbacks& callbacks);
  void stop();

 private:
  struct connection;
  void accept_clients();
  bool watch(connection& peer);
  void exchange(connection& peer);
  bool prepare_frame(connection& peer);
  bool finish_frame(connection& peer);
  [[nodiscard]] size_t payload_size(int sequence) const;
  void reap();

  event_looper loop_;                                      // 由 nativeRun 所在线程驱动
  std::atomic<bool> cancelled_{false};                     // 其它线程发起取消，不在回调中释放套接字
  std::unique_ptr<connection> listener_;                   // 发送端只监听二维码中的 Wi-Fi 地址
  std::list<connection> peers_;                            // 整批 epoll 事件分发完之前保持地址稳定
  connection* active_ = nullptr;                           // 接收端的连接或发送端首个认证成功的连接
  direct_callbacks* callbacks_ = nullptr;                  // 仅在同步 run 期间有效
  std::chrono::steady_clock::time_point expires_{};        // 无效握手不能延长二维码的有效期
  bool sender_ = false;                                    // 发送端监听，接收端发起连接
  int port_ = 0;                                           // 绑定成功后由内核分配的本地端口
  int fd_book_ = -1;                                       // 借用调用方的文件，不修改其当前位置
  int64_t size_ = 0;                                       // 二维码指定的文件长度
  int64_t transferred_ = 0;                                // 已处理的完整正文块字节数
  std::string name_;                                       // 发送端提供的 UTF-8 文件名
  std::string request_;                                    // 协议版本和本次请求的文件长度
  int result_ = 0;                                         // 只有完整确认帧才算传输成功
};

} // namespace roy
