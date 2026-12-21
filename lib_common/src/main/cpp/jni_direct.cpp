#include "jni_direct.h"

#include <cstddef>
#include <cstdint>
#include <memory>
#include <string>
#include <string_view>
#include <utility>

#include "transfer/direct_transfer.h"

namespace {

std::string bytes(JNIEnv* env, jbyteArray array) {
  if (env->ExceptionCheck() || nullptr == array) {
    return {};
  }
  const auto size = env->GetArrayLength(array);
  std::string value(static_cast<size_t>(size), '\0');
  if (0 < size) {
    env->GetByteArrayRegion(array, 0, size, reinterpret_cast<jbyte*>(value.data()));
  }
  return value;
}

jbyteArray to_array(JNIEnv* env, std::string_view data) {
  const auto size = static_cast<jsize>(data.size());
  const auto array = env->NewByteArray(size);
  if (nullptr != array) {
    env->SetByteArrayRegion(array, 0, size, reinterpret_cast<const jbyte*>(data.data()));
  }
  return array;
}

} // namespace

FXN_DIRECT(jlong, nativeCreate, jlong network, jbyteArray local, jbyteArray peer, jint port, jint fd, jlong size, jbyteArray name) {
  // Only an explicit empty peer denotes a listener.
  if (nullptr == local || nullptr == peer || nullptr == name) {
    return 0;
  }
  const auto address = bytes(env, local);
  const auto remote = bytes(env, peer);
  auto filename = bytes(env, name);
  if (env->ExceptionCheck()) {
    return 0;
  }
  auto transfer = std::make_unique<roy::direct_transfer>();
  if (!transfer->open(static_cast<uint64_t>(network), address, remote, port, fd, size, std::move(filename))) {
    return 0;
  }
  return reinterpret_cast<jlong>(transfer.release());
}

FXN_DIRECT(jint, nativePort, jlong handle) {
  return reinterpret_cast<roy::direct_transfer*>(handle)->port();
}

FXN_DIRECT(jint, nativeRun, jlong handle) {
  auto* transfer = reinterpret_cast<roy::direct_transfer*>(handle);
  const auto type = env->GetObjectClass(owner);
  if (nullptr == type) {
    return 0;
  }
  const auto transform = env->GetMethodID(type, "transform", "(I[BZ)[B");
  if (nullptr == transform) {
    return 0;
  }
  const auto accept_name = env->GetMethodID(type, "acceptName", "([B)Z");
  if (nullptr == accept_name) {
    return 0;
  }
  const auto progress = env->GetMethodID(type, "progress", "(J)V");
  if (nullptr == progress) {
    return 0;
  }
  // 所有回调仅在本次 nativeRun 的线程执行，不缓存线程或页面引用。
  const auto failed = [env, transfer]() {
    if (env->ExceptionCheck()) {
      transfer->stop();
      return true;
    }
    return false;
  };
  roy::direct_callbacks callbacks;
  callbacks.transform_ = [=](int sequence, std::string_view input, bool encrypt) -> std::string {
    if (failed()) {
      return {};
    }
    const auto source = to_array(env, input);
    if (failed()) {
      return {};
    }
    const auto output = static_cast<jbyteArray>(env->CallObjectMethod(owner, transform, static_cast<jint>(sequence), source, encrypt ? JNI_TRUE : JNI_FALSE));
    env->DeleteLocalRef(source);
    if (failed() || nullptr == output) {
      return {};
    }
    auto result = bytes(env, output);
    env->DeleteLocalRef(output);
    if (failed()) {
      return {};
    }
    return result;
  };
  callbacks.accept_name_ = [=](std::string_view filename) {
    if (failed()) {
      return false;
    }
    const auto name = to_array(env, filename);
    if (failed()) {
      return false;
    }
    const auto accepted = env->CallBooleanMethod(owner, accept_name, name);
    env->DeleteLocalRef(name);
    return !failed() && JNI_TRUE == accepted;
  };
  callbacks.progress_ = [=](int64_t count) {
    if (!failed()) {
      env->CallVoidMethod(owner, progress, static_cast<jlong>(count));
      failed();
    }
  };
  return transfer->run(callbacks);
}

FXN_DIRECT(void, nativeStop, jlong handle) {
  reinterpret_cast<roy::direct_transfer*>(handle)->stop();
}

FXN_DIRECT(void, nativeDestroy, jlong handle) {
  delete reinterpret_cast<roy::direct_transfer*>(handle);
}
