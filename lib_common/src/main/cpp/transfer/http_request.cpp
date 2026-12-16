#include "http_request.h"

#include <algorithm>
#include <charconv>
#include <cctype>
#include <unordered_map>

namespace roy {
namespace {

std::string_view take_line(std::string_view& header) {
  const auto end = header.find("\r\n");
  const auto line = header.substr(0, end);
  header.remove_prefix(std::string_view::npos == end ? header.size() : end + 2);
  return line;
}

} // namespace

std::optional<http_request> http_request::parse(std::string_view header, std::string_view host) {
  http_request request;
  const auto line = take_line(header);
  if ("GET / HTTP/1.1" == line) {
    request.route_ = route::kHome;
  } else if ("POST /pair HTTP/1.1" == line) {
    request.route_ = route::kPair;
  } else if ("GET /status HTTP/1.1" == line) {
    request.route_ = route::kStatus;
  } else if ("POST /upload HTTP/1.1" == line) {
    request.route_ = route::kUpload;
  } else {
    return std::nullopt;
  }

  std::unordered_map<std::string, std::string_view> fields;
  for (; !header.empty();) {
    const auto row = take_line(header);
    if (row.empty()) {
      break;
    }
    const auto separator = row.find(':');
    if (std::string_view::npos == separator || 0 == separator) {
      return std::nullopt;
    }
    std::string name(row.substr(0, separator));
    std::transform(name.begin(), name.end(), name.begin(), [](unsigned char c) {
      return static_cast<char>(std::tolower(c));
    });
    auto value = row.substr(separator + 1);
    const auto start = value.find_first_not_of(" \t");
    value = std::string_view::npos == start ? std::string_view{} : value.substr(start);
    if (!fields.emplace(name, value).second) {
      return std::nullopt;
    }
  }
  if (host != fields["host"] || 0 != fields.count("transfer-encoding")) {
    return std::nullopt;
  }
  if (route::kHome != request.route_ && "1" != fields["x-reader"]) {
    return std::nullopt;
  }
  if (route::kStatus == request.route_ || route::kUpload == request.route_) {
    const auto token = fields["x-session"];
    if (64 != token.size() || std::string_view::npos != token.find_first_not_of("0123456789abcdef")) {
      return std::nullopt;
    }
    request.session_ = token;
  }
  if (route::kUpload == request.route_) {
    const auto size = fields["content-length"];
    const auto name = fields["x-filename"];
    if (size.empty() || name.empty() || 2048 < name.size()) {
      return std::nullopt;
    }
    for (const unsigned char c : name) {
      if (33 > c || 126 < c) {
        return std::nullopt;
      }
    }
    const auto end = size.data() + size.size();
    const auto parsed = std::from_chars(size.data(), end, request.length_);
    if (std::errc{} != parsed.ec || parsed.ptr != end || 0 == request.length_ || 512ULL * 1024 * 1024 < request.length_) {
      return std::nullopt;
    }
    std::string suffix(name.substr(name.size() > 5 ? name.size() - 5 : 0));
    std::transform(suffix.begin(), suffix.end(), suffix.begin(), [](unsigned char c) {
      return static_cast<char>(std::tolower(c));
    });
    if (".epub" != suffix && (4 > suffix.size() || ".txt" != suffix.substr(suffix.size() - 4))) {
      return std::nullopt;
    }
    request.filename_ = name;
  }
  return request;
}

} // namespace roy
