#pragma once

#include <jni.h>

#define FXN_SQLITE_DATABASE(RETURN_TYPE, FXN_NAME, ...)                     \
  extern "C" JNIEXPORT RETURN_TYPE JNICALL                                  \
  Java_com_roy_android_reader_common_sqlite_SQLiteDatabase_##FXN_NAME       \
  (JNIEnv* env, jclass clazz, ##__VA_ARGS__)

#define FXN_SQLITE_STATEMENT(RETURN_TYPE, FXN_NAME, ...)                    \
  extern "C" JNIEXPORT RETURN_TYPE JNICALL                                  \
  Java_com_roy_android_reader_common_sqlite_SQLiteStatement_##FXN_NAME      \
  (JNIEnv* env, jclass clazz, ##__VA_ARGS__)

#define FXN_SQLITE_CURSOR(RETURN_TYPE, FXN_NAME, ...)                       \
  extern "C" JNIEXPORT RETURN_TYPE JNICALL                                  \
  Java_com_roy_android_reader_common_sqlite_SQLiteCursor_##FXN_NAME         \
  (JNIEnv* env, jclass clazz, ##__VA_ARGS__)
