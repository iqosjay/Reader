#pragma once

#include <jni.h>

#define FXN_MY_LOGGER(RETURN_TYPE, FXN_NAME, ...)                       \
  extern "C" JNIEXPORT RETURN_TYPE JNICALL                              \
  Java_com_roy_android_reader_common_util_MyLogger_##FXN_NAME           \
  (JNIEnv* env, jclass clazz, ##__VA_ARGS__)
