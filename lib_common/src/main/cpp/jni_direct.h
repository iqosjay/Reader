#pragma once

#include <jni.h>

#define FXN_DIRECT(RETURN_TYPE, FXN_NAME, ...)                          \
  extern "C" JNIEXPORT RETURN_TYPE JNICALL                              \
  Java_com_roy_android_reader_common_transfer_DirectTransfer_##FXN_NAME \
  (JNIEnv* env, jobject owner, ##__VA_ARGS__)
