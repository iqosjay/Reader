#include "http_request.h"

#include <algorithm>
#include <cctype>
#include <charconv>
#include <cstddef>
#include <unordered_map>

namespace roy {
namespace {

constexpr size_t kSessionLength = 64;
constexpr size_t kNameLimit = 2048;
constexpr uint64_t kFileLimit = 512ULL * 1024 * 1024;
constexpr std::string_view kLineTerminator = "\r\n";

constexpr std::string_view kHomeRequest = "GET / HTTP/1.1";
constexpr std::string_view kPairRequest = "POST /pair HTTP/1.1";
constexpr std::string_view kStatusRequest = "GET /status HTTP/1.1";
constexpr std::string_view kUploadRequest = "POST /upload HTTP/1.1";

constexpr char kHostHeader[] = "host";
constexpr char kEncodingHeader[] = "transfer-encoding";
constexpr char kReaderHeader[] = "x-reader";
constexpr char kSessionHeader[] = "x-session";
constexpr char kLengthHeader[] = "content-length";
constexpr char kFilenameHeader[] = "x-filename";

constexpr std::string_view kReaderMarker = "1";
constexpr std::string_view kHexDigits = "0123456789abcdef";
constexpr std::string_view kEpubSuffix = ".epub";
constexpr std::string_view kTextSuffix = ".txt";

std::string_view take_line(std::string_view& header) {
  const auto end = header.find(kLineTerminator);
  const auto line = header.substr(0, end);
  header.remove_prefix(std::string_view::npos == end ? header.size() : end + kLineTerminator.size());
  return line;
}

} // namespace

std::optional<http_request> http_request::parse(std::string_view header, std::string_view host) {
  http_request request;
  const auto line = take_line(header);
  if (kHomeRequest == line) {
    request.route_ = route::kHome;
  } else if (kPairRequest == line) {
    request.route_ = route::kPair;
  } else if (kStatusRequest == line) {
    request.route_ = route::kStatus;
  } else if (kUploadRequest == line) {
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
  if (host != fields[kHostHeader] || 0 != fields.count(kEncodingHeader)) {
    return std::nullopt;
  }
  if (route::kHome != request.route_ && kReaderMarker != fields[kReaderHeader]) {
    return std::nullopt;
  }
  if (route::kStatus == request.route_ || route::kUpload == request.route_) {
    const auto token = fields[kSessionHeader];
    if (kSessionLength != token.size() || std::string_view::npos != token.find_first_not_of(kHexDigits)) {
      return std::nullopt;
    }
    request.session_ = token;
  }
  if (route::kUpload == request.route_) {
    const auto size = fields[kLengthHeader];
    const auto name = fields[kFilenameHeader];
    if (size.empty() || name.empty() || kNameLimit < name.size()) {
      return std::nullopt;
    }
    for (const unsigned char c : name) {
      if (33 > c || 126 < c) {
        return std::nullopt;
      }
    }
    const auto end = size.data() + size.size();
    const auto parsed = std::from_chars(size.data(), end, request.length_);
    if (std::errc{} != parsed.ec || parsed.ptr != end || 0 == request.length_ || kFileLimit < request.length_) {
      return std::nullopt;
    }
    constexpr auto kSuffixLength = std::max(kEpubSuffix.size(), kTextSuffix.size());
    std::string suffix(name.substr(kSuffixLength < name.size() ? name.size() - kSuffixLength : 0));
    std::transform(suffix.begin(), suffix.end(), suffix.begin(), [](unsigned char c) {
      return static_cast<char>(std::tolower(c));
    });
    const std::string_view extension(suffix);
    if (kEpubSuffix != extension && (kTextSuffix.size() > extension.size() || kTextSuffix != extension.substr(extension.size() - kTextSuffix.size()))) {
      return std::nullopt;
    }
    request.filename_ = name;
  }
  return request;
}

} // namespace roy
