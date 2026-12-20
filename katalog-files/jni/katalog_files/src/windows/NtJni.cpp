#include "katalog/files/windows/FileCalls.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/windows/WideText.h"
#include "katalog_files_jni.h"

#include <cstdint>

using katalog::files::windows::BasicTimes;
using katalog::files::windows::FileCalls;
using katalog::files::windows::OpenRequest;
using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;
using katalog::native::windows::WideText;

namespace errors = katalog::native::errors;

namespace {

constexpr std::uint32_t dispositionMask = 0xFFU;
constexpr unsigned objectAttributesShift = 8U;

}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtHandleNative_openRoot(JNIEnv* env, jclass /*type*/,
                                                                                           jobject path,
                                                                                           jint characters,
                                                                                           jboolean isSearching) {
    return guarded([&]() -> jlong {
        const WideText root(DirectBuffer(env, path), characters);
        if (!root.isValid() || root.get().empty()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return FileCalls::openRoot(root.get(), isSearching == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtHandleNative_openBeneath(
    JNIEnv* env, jclass /*type*/, jlong parent, jobject name, jint characters, jint access, jint options, jint flags,
    jobject descriptor, jint descriptorCharacters) {
    return guarded([&]() -> jlong {
        const WideText child(DirectBuffer(env, name), characters);
        const WideText security(DirectBuffer(env, descriptor), descriptorCharacters);
        if (!child.isValid() || !security.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        const auto packed = static_cast<std::uint32_t>(flags);
        const OpenRequest request{
            .access = access,
            .disposition = static_cast<jint>(packed & dispositionMask),
            .options = options,
            .objectAttributes = static_cast<jint>(packed >> objectAttributesShift),
        };
        return FileCalls::openBeneath(parent, child.get(), request, security.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtHandleNative_close(JNIEnv* /*env*/,
                                                                                        jclass /*type*/, jlong handle) {
    return FileCalls::close(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtHandleNative_finalPath(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint characters) {
    return FileCalls::finalPath(handle, DirectBuffer(env, buffer), characters);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtHandleNative_currentUserSid(JNIEnv* env,
                                                                                                 jclass /*type*/,
                                                                                                 jobject buffer,
                                                                                                 jint characters) {
    return FileCalls::currentUserSid(DirectBuffer(env, buffer), characters);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtIoNative_read(JNIEnv* env, jclass /*type*/,
                                                                                   jlong handle, jlong position,
                                                                                   jobject buffer, jint length) {
    return FileCalls::read(handle, position, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtIoNative_write(JNIEnv* env, jclass /*type*/,
                                                                                    jlong handle, jlong position,
                                                                                    jobject buffer, jint length) {
    return FileCalls::write(handle, position, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtIoNative_flush(JNIEnv* /*env*/, jclass /*type*/,
                                                                                    jlong handle) {
    return FileCalls::flush(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtIoNative_truncate(JNIEnv* /*env*/, jclass /*type*/,
                                                                                       jlong handle, jlong size) {
    return FileCalls::truncate(handle, size);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtIoNative_lock(JNIEnv* /*env*/, jclass /*type*/,
                                                                                   jlong handle, jlong position,
                                                                                   jlong size, jboolean isExclusive) {
    return FileCalls::lock(handle, position, size, isExclusive == JNI_TRUE);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtIoNative_unlock(JNIEnv* /*env*/, jclass /*type*/,
                                                                                     jlong handle, jlong position,
                                                                                     jlong size) {
    return FileCalls::unlock(handle, position, size);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_stat(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint length) {
    return FileCalls::stat(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_identify(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint length) {
    return FileCalls::identify(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_readDirectory(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint length, jboolean isRestarting) {
    return FileCalls::readDirectory(handle, DirectBuffer(env, buffer), length, isRestarting == JNI_TRUE);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_rename(
    JNIEnv* env, jclass /*type*/, jlong handle, jlong targetParent, jobject name, jint characters,
    jboolean isReplacing) {
    return guarded([&]() -> jlong {
        const WideText target(DirectBuffer(env, name), characters);
        if (!target.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return FileCalls::rename(handle, targetParent, target.get(), isReplacing == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_link(
    JNIEnv* env, jclass /*type*/, jlong handle, jlong targetParent, jobject name, jint characters) {
    return guarded([&]() -> jlong {
        const WideText target(DirectBuffer(env, name), characters);
        if (!target.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return FileCalls::link(handle, targetParent, target.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_dispose(JNIEnv* /*env*/,
                                                                                               jclass /*type*/,
                                                                                               jlong handle) {
    return FileCalls::dispose(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_readReparse(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint length) {
    return FileCalls::readReparse(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_writeReparse(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint length) {
    return FileCalls::writeReparse(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_setBasic(
    JNIEnv* /*env*/, jclass /*type*/, jlong handle, jlong creation, jlong lastAccess, jlong lastWrite,
    jint attributes) {
    const BasicTimes times{.creation = creation, .lastAccess = lastAccess, .lastWrite = lastWrite};
    return FileCalls::setBasic(handle, times, attributes);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_NtInformationNative_ownerSid(
    JNIEnv* env, jclass /*type*/, jlong handle, jobject buffer, jint characters) {
    return FileCalls::ownerSid(handle, DirectBuffer(env, buffer), characters);
}
