#ifdef __linux__

#include "katalog/files/posix/InotifyCalls.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/Utf8Text.h"
#include "katalog_files_jni.h"

using katalog::files::posix::InotifyCalls;
using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;
using katalog::native::Utf8Text;

namespace errors = katalog::native::errors;

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_InotifyNative_open(JNIEnv* /*env*/,
                                                                                      jclass /*type*/) {
    return InotifyCalls::open();
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_InotifyNative_add(JNIEnv* env, jclass /*type*/,
                                                                                     jlong handle, jobject path,
                                                                                     jint length, jint mask) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, path), length);
        if (!text.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return InotifyCalls::add(handle, text.get(), mask);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_InotifyNative_poll(JNIEnv* /*env*/, jclass /*type*/,
                                                                                      jlong handle,
                                                                                      jint timeoutMillis) {
    return InotifyCalls::wait(handle, timeoutMillis);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_InotifyNative_read(JNIEnv* env, jclass /*type*/,
                                                                                      jlong handle, jobject buffer,
                                                                                      jint capacity) {
    return InotifyCalls::read(handle, DirectBuffer(env, buffer), capacity);
}

#endif
