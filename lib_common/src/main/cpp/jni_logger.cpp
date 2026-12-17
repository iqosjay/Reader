#include "jni_logger.h"

#include "common/logger.h"

FXN_MY_LOGGER(jboolean, isNativeLogcatEnabled) {
  return roy::kLogcatEnabled ? JNI_TRUE : JNI_FALSE;
}
