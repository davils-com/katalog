#include "katalog/files/darwin/EventStream.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/Utf8Text.h"
#include "katalog_files_jni.h"

#include <string>

using katalog::files::darwin::EventStream;
using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;
using katalog::native::Utf8Text;

namespace errors = katalog::native::errors;

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_FsEventsNative_open(JNIEnv* env, jclass /*type*/,
                                                                                       jobject path, jint length,
                                                                                       jint latencyMillis,
                                                                                       jint queueBytes) {
    return guarded([&]() -> jlong {
        const Utf8Text root(DirectBuffer(env, path), length);
        if (!root.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return EventStream::open(std::string(root.get()), latencyMillis, queueBytes);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_FsEventsNative_read(JNIEnv* env, jclass /*type*/,
                                                                                       jlong handle, jobject buffer,
                                                                                       jint length,
                                                                                       jint timeoutMillis) {
    const auto stream = EventStream::table().find(handle);
    if (stream == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return stream->read(DirectBuffer(env, buffer), length, timeoutMillis);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_FsEventsNative_cancel(JNIEnv* /*env*/,
                                                                                         jclass /*type*/,
                                                                                         jlong handle) {
    const auto stream = EventStream::table().find(handle);
    if (stream == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    stream->cancel();
    return NativeResult::of(0U);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_FsEventsNative_close(JNIEnv* /*env*/,
                                                                                        jclass /*type*/, jlong handle) {
    const auto stream = EventStream::table().remove(handle);
    if (stream == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    stream->cancel();
    return NativeResult::of(0U);
}
