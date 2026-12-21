#pragma once

#include <cstdlib>

#if defined(LOGCAT_ENABLED)
#include <cstdint>
#include <sstream>
#include <utility>
#endif

// The assignment consumes the whole << chain. A disabled log skips its arguments too.
#define READER_LOG(LEVEL) \
  !::roy::kLogcatEnabled ? static_cast<void>(0) : ::roy::logger::logcat() = ::roy::logger(::roy::log_level::LEVEL)

#define LOGV READER_LOG(kVerbose)
#define LOGD READER_LOG(kDebug)
#define LOGI READER_LOG(kInfo)
#define LOGW READER_LOG(kWarning)
#define LOGE READER_LOG(kError)
#define LOGF READER_LOG(kFatal)

#define ASSERT(COND)                                       \
  do {                                                     \
    if (!(COND)) {                                         \
      if constexpr (::roy::kLogcatEnabled) {               \
        ::roy::Abort(__func__, __FILE__, __LINE__, #COND); \
      } else {                                             \
        ::std::abort();                                    \
      }                                                    \
    }                                                      \
  } while (0)

namespace roy {

#if defined(LOGCAT_ENABLED)
inline constexpr bool kLogcatEnabled = true;
#else
inline constexpr bool kLogcatEnabled = false;
#endif

enum class log_level {
  kVerbose,
  kDebug,
  kInfo,
  kWarning,
  kError,
  kFatal
};

class logger {
 public:
  explicit logger(log_level level);
  ~logger();

#if defined(LOGCAT_ENABLED)
  logger& operator<<(int8_t n);
  logger& operator<<(uint8_t n);
  logger& operator<<(bool flag);
#endif

  template<typename T>
  logger& operator<<(T&& data);

  struct logcat final {
    void operator=(const logger& entry);
  };

 private:
  void print_logcat() const;

  const log_level level_;     // 保留本条消息的日志等级，输出时选择对应 logcat 优先级
#if defined(LOGCAT_ENABLED)
  std::stringstream stream_;  // 按条暂存消息，避免多个线程的流式输出交错
#endif
};

template<typename T>
inline logger& logger::operator<<(T&& data) {
#if defined(LOGCAT_ENABLED)
  stream_ << std::forward<T>(data);
#endif
  return *this;
}

inline void logger::logcat::operator=(const logger& entry) {
  entry.print_logcat();
}

[[noreturn]] void Abort(const char* func, const char* file, int line, const char* cond);

} // namespace roy
