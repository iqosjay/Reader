#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

namespace roy {

enum class route {
  kHome,
  kPair,
  kStatus,
  kUpload
};

struct http_request {
  route route_ = route::kHome;  // 仅允许传书页使用的四种请求
  uint64_t length_ = 0;         // 已校验的正文长度
  std::string session_;         // 浏览器标签页的临时凭证
  std::string filename_;        // 文件名保留百分号编码，绝不用于构造路径

  static std::optional<http_request> parse(std::string_view header, std::string_view host);
};

} // namespace roy
