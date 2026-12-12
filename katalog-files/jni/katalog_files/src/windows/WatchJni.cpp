#include "katalog/files/windows/DirectoryWatch.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/windows/WideText.h"
#include "katalog_files_jni.h"

using katalog::files::windows::DirectoryWatch;
using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;
using katalog::native::windows::WideText;

namespace errors = katalog::native::errors;

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_DirectoryWatchNative_open(
    JNIEnv* env, jclass /*type*/, jobject path, jint characters, jint bufferBytes) {
    return guarded([&]() -> jlong {
        const WideText root(DirectBuffer(env, path), characters);
        if (!root.isValid() || root.get().empty()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return DirectoryWatch::open(root.get(), bufferBytes);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_DirectoryWatchNative_read(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint length, jint timeoutMillis) {
    const auto watch = DirectoryWatch::table().find(handle);
    if (watch == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return watch->read(DirectBuffer(env, buffer), length, timeoutMillis);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_DirectoryWatchNative_cancel(JNIEnv* /*env*/,
                                                                                               jclass /*type*/,
                                                                                               jlong handle) {
    const auto watch = DirectoryWatch::table().find(handle);
    if (watch == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return watch->cancel();
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_DirectoryWatchNative_close(JNIEnv* /*env*/,
                                                                                              jclass /*type*/,
                                                                                              jlong handle) {
    const auto watch = DirectoryWatch::table().remove(handle);
    if (watch == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    static_cast<void>(watch->cancel());
    return NativeResult::of(0U);
}
