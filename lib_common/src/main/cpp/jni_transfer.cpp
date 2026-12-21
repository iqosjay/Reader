#include "jni_transfer.h"

#include <cstddef>
#include <cstdint>
#include <memory>
#include <string>
#include <utility>

#include "transfer/transfer_server.h"

namespace {

std::string bytes(JNIEnv* env, jbyteArray array) {
  if (nullptr == array) {
    return {};
  }
  const auto size = env->GetArrayLength(array);
  std::string value(static_cast<size_t>(size), '\0');
  env->GetByteArrayRegion(array, 0, size, reinterpret_cast<jbyte*>(value.data()));
  return value;
}

} // namespace

FXN_TRANSFER(jlong, nativeCreate, jlong network, jbyteArray address, jbyteArray directory, jobjectArray resources) {
  roy::transfer_server::resources strings;
  const auto count = static_cast<jsize>(strings.size());
  if (count != env->GetArrayLength(resources)) {
    return 0;
  }
  for (jsize i = 0; count > i; ++i) {
    const auto array = static_cast<jbyteArray>(env->GetObjectArrayElement(resources, i));
    strings[i] = bytes(env, array);
    env->DeleteLocalRef(array);
    if (env->ExceptionCheck()) {
      return 0;
    }
  }
  auto server = std::make_unique<roy::transfer_server>(bytes(env, directory), std::move(strings));
  if (!server->listen_on(static_cast<uint64_t>(network), bytes(env, address))) {
    return 0;
  }
  return reinterpret_cast<jlong>(server.release());
}

FXN_TRANSFER(jint, nativePort, jlong handle) {
  return reinterpret_cast<roy::transfer_server*>(handle)->port();
}

FXN_TRANSFER(jboolean, nativeRun, jlong handle) {
  auto* server = reinterpret_cast<roy::transfer_server*>(handle);
  const auto type = env->GetObjectClass(owner);
  const auto pair = env->GetMethodID(type, "pair", "()[B");
  const auto status = env->GetMethodID(type, "status", "(Ljava/lang/String;)I");
  const auto save = env->GetMethodID(type, "save", "(JILjava/lang/String;)Z");
  if (nullptr == pair || nullptr == status || nullptr == save) {
    return JNI_FALSE;
  }
  // 所有 Java 回调仅在 nativeRun 的调用线程执行，异步导入结果通过 eventfd 回到此线程。
  const auto failed = [env, server]() {
    if (env->ExceptionCheck()) {
      server->stop();
      return true;
    }
    return false;
  };
  roy::transfer_callbacks callbacks;
  callbacks.pair_ = [=]() -> std::string {
    if (failed()) {
      return {};
    }
    const auto data = static_cast<jbyteArray>(env->CallObjectMethod(owner, pair));
    if (failed()) {
      return {};
    }
    auto result = bytes(env, data);
    env->DeleteLocalRef(data);
    return result;
  };
  callbacks.status_ = [=](const std::string& session) {
    if (failed()) {
      return 0;
    }
    const auto token = env->NewStringUTF(session.c_str());
    if (failed()) {
      return 0;
    }
    const int result = env->CallIntMethod(owner, status, token);
    env->DeleteLocalRef(token);
    return failed() ? 0 : result;
  };
  callbacks.save_ = [=](int64_t id, int fd, const std::string& name) {
    if (failed()) {
      return false;
    }
    const auto filename = env->NewStringUTF(name.c_str());
    if (failed()) {
      return false;
    }
    const auto result = env->CallBooleanMethod(owner, save, static_cast<jlong>(id), fd, filename);
    env->DeleteLocalRef(filename);
    return !failed() && JNI_TRUE == result;
  };
  return server->run(callbacks) ? JNI_TRUE : JNI_FALSE;
}

FXN_TRANSFER(void, nativeComplete, jlong handle, jlong id, jint result) {
  reinterpret_cast<roy::transfer_server*>(handle)->complete(id, result);
}

FXN_TRANSFER(void, nativeStop, jlong handle) {
  reinterpret_cast<roy::transfer_server*>(handle)->stop();
}

FXN_TRANSFER(void, nativeDestroy, jlong handle) {
  delete reinterpret_cast<roy::transfer_server*>(handle);
}
