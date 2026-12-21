#include "logger.h"

#if defined(LOGCAT_ENABLED)
#include <android/log.h>
#endif

namespace roy {

#if defined(LOGCAT_ENABLED)
namespace {

constexpr char kLogTag[] = "Reader";

constexpr int priority(log_level level) {
  switch (level) {
    case log_level::kVerbose: {
      return ANDROID_LOG_VERBOSE;
    }
    case log_level::kDebug: {
      return ANDROID_LOG_DEBUG;
    }
    case log_level::kInfo: {
      return ANDROID_LOG_INFO;
    }
    case log_level::kWarning: {
      return ANDROID_LOG_WARN;
    }
    case log_level::kError: {
      return ANDROID_LOG_ERROR;
    }
    case log_level::kFatal: {
      return ANDROID_LOG_FATAL;
    }
  }
  return ANDROID_LOG_INFO;
}

} // namespace
#endif

logger::logger(log_level level) : level_(level) {}

logger::~logger() = default;

void logger::print_logcat() const {
#if defined(LOGCAT_ENABLED)
  __android_log_write(priority(level_), kLogTag, stream_.str().c_str());
#endif
}

#if defined(LOGCAT_ENABLED)

logger& logger::operator<<(int8_t n) {
  stream_ << static_cast<int32_t>(n);
  return *this;
}

logger& logger::operator<<(uint8_t n) {
  stream_ << static_cast<uint32_t>(n);
  return *this;
}

logger& logger::operator<<(bool flag) {
  stream_ << (flag ? "true" : "false");
  return *this;
}

#endif

[[noreturn]] void Abort(const char* func, const char* file, int line, const char* cond) {
#if defined(LOGCAT_ENABLED)
  __android_log_print(ANDROID_LOG_FATAL, kLogTag, "%s:%d %s assertion failed: %s", file, line, func, cond);
#endif
  std::abort();
}

} // namespace roy
