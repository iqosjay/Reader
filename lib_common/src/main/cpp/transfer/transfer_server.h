#pragma once

#include <array>
#include <cstdint>
#include <functional>
#include <memory>
#include <string>
#include <string_view>
#include <unordered_map>

#include "../event/event_looper.h"

namespace roy {

struct transfer_callbacks {
  std::function<std::string()> pair_;                           // 为浏览器生成本次扫码图案
  std::function<int(const std::string&)> status_;               // 查询该浏览器的授权状态
  std::function<bool(int64_t, int, const std::string&)> save_;  // 交付只在回调期间有效的文件描述符
};

class transfer_server {
 public:
  using resources = std::array<std::string, 6>;

  transfer_server(std::string directory, resources strings);
  ~transfer_server();
  bool listen_on(uint64_t network, const std::string& address);
  [[nodiscard]] int port() const;
  bool run(transfer_callbacks& callbacks);
  void complete(int64_t id, int result);
  void stop();

 private:
  struct connection;
  void accept_clients();
  void read_client(connection& client);
  void write_client(connection& client);
  void handle_header(connection& client, std::string_view header);
  void receive_body(connection& client, std::string_view data);
  void reap();

  event_looper loop_;                                               // 连接状态只在循环线程修改
  int fd_listen_ = -1;                                              // 绑定当前 Wi-Fi 地址
  int port_ = 0;                                                    // 内核分配的端口
  std::string host_;                                                // 校验 HTTP Host
  std::string directory_;                                           // 仅允许在应用缓存目录暂存
  resources strings_;                                               // 本次启动的本地化网页与响应
  std::unique_ptr<channel> listener_;                               // 接收连接就绪事件
  transfer_callbacks* callbacks_ = nullptr;                         // 只在同步 run 调用期间借用
  int64_t id_next_ = 0;                                             // 异步结果按序号匹配，防止 fd 复用
  std::unordered_map<int64_t, std::unique_ptr<connection>> peers_;  // 批次结束后统一清理失效连接
};

} // namespace roy
