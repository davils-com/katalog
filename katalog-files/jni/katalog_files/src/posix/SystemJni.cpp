#include "katalog/files/posix/SystemCalls.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/Utf8Text.h"
#include "katalog_files_jni.h"

using katalog::files::posix::SystemCalls;
using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;
using katalog::native::Utf8Text;

namespace errors = katalog::native::errors;

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixSystemNative_userId(JNIEnv* env,
                                                                                            jclass /*type*/,
                                                                                            jobject name, jint length) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), length);
        if (!text.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return SystemCalls::userId(text.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixSystemNative_groupId(JNIEnv* env,
                                                                                             jclass /*type*/,
                                                                                             jobject name,
                                                                                             jint length) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), length);
        if (!text.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return SystemCalls::groupId(text.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixSystemNative_userName(JNIEnv* env,
                                                                                              jclass /*type*/,
                                                                                              jint user, jobject buffer,
                                                                                              jint capacity) {
    return SystemCalls::userName(user, DirectBuffer(env, buffer), capacity);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixSystemNative_groupName(
    JNIEnv* env, jclass /*type*/, jint group, jobject buffer, jint capacity) {
    return SystemCalls::groupName(group, DirectBuffer(env, buffer), capacity);
}
