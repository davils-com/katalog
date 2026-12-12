#include "katalog/files/posix/Descriptor.h"
#include "katalog/files/posix/IoCalls.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog_files_jni.h"

using katalog::files::posix::Descriptor;
using katalog::files::posix::IoCalls;
using katalog::native::DirectBuffer;

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_stat(JNIEnv* env, jclass /*type*/,
                                                                                      jlong handle, jobject record) {
    return IoCalls::stat(handle, DirectBuffer(env, record));
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_read(JNIEnv* env, jclass /*type*/,
                                                                                      jlong handle, jlong position,
                                                                                      jobject buffer, jint length) {
    return IoCalls::read(handle, position, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_write(JNIEnv* env, jclass /*type*/,
                                                                                       jlong handle, jlong position,
                                                                                       jobject buffer, jint length) {
    return IoCalls::write(handle, position, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_append(JNIEnv* env, jclass /*type*/,
                                                                                        jlong handle, jobject buffer,
                                                                                        jint length) {
    return IoCalls::append(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_truncate(JNIEnv* /*env*/,
                                                                                          jclass /*type*/, jlong handle,
                                                                                          jlong size) {
    return IoCalls::truncate(handle, size);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_changeMode(JNIEnv* /*env*/,
                                                                                            jclass /*type*/,
                                                                                            jlong handle, jint mode) {
    return IoCalls::changeMode(handle, mode);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_sync(JNIEnv* /*env*/, jclass /*type*/,
                                                                                      jlong handle, jint kind) {
    return IoCalls::sync(handle, kind);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_lock(JNIEnv* /*env*/, jclass /*type*/,
                                                                                      jlong handle,
                                                                                      jboolean isPerOpenFile, jint kind,
                                                                                      jlong position, jlong size) {
    return IoCalls::lock(handle, isPerOpenFile == JNI_TRUE, kind, position, size);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixIoNative_close(JNIEnv* /*env*/, jclass /*type*/,
                                                                                       jlong handle) {
    return Descriptor::close(handle);
}
