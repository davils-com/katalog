#include "katalog/files/posix/EntryCalls.h"
#include "katalog/files/posix/Listing.h"
#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/Utf8Text.h"
#include "katalog_files_jni.h"

using katalog::files::posix::EntryCalls;
using katalog::files::posix::Listing;
using katalog::files::posix::TimesRequest;
using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;
using katalog::native::Utf8Text;

namespace errors = katalog::native::errors;

namespace {

[[nodiscard]] jlong invalidText() noexcept {
    return NativeResult::error(errors::invalidArgument);
}

}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_openDirectory(JNIEnv* env,
                                                                                                    jclass /*type*/,
                                                                                                    jobject path,
                                                                                                    jint length) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, path), length);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::openDirectory(text.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_searchDirectory(
    JNIEnv* env, jclass /*type*/, jobject path, jint length) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, path), length);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::searchDirectory(text.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_openAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jint flags, jint mode) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::openAt(directory, text.get(), flags, mode);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_statAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jboolean isFollowingLinks,
    jobject record) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::statAt(directory, text.get(), isFollowingLinks == JNI_TRUE, DirectBuffer(env, record));
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_makeDirectoryAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jint mode) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::makeDirectoryAt(directory, text.get(), mode);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_symbolicLinkAt(
    JNIEnv* env, jclass /*type*/, jobject target, jint targetLength, jlong directory, jobject name, jint nameLength) {
    return guarded([&]() -> jlong {
        const Utf8Text targetText(DirectBuffer(env, target), targetLength);
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!targetText.isValid() || !text.isValid()) {
            return invalidText();
        }
        return EntryCalls::symbolicLinkAt(targetText.get(), directory, text.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_linkAt(
    JNIEnv* env, jclass /*type*/, jlong sourceDirectory, jobject sourceName, jint sourceLength, jlong directory,
    jobject name, jint nameLength) {
    return guarded([&]() -> jlong {
        const Utf8Text sourceText(DirectBuffer(env, sourceName), sourceLength);
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!sourceText.isValid() || !text.isValid()) {
            return invalidText();
        }
        return EntryCalls::linkAt(sourceDirectory, sourceText.get(), directory, text.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_readLinkAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jobject buffer, jint capacity) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::readLinkAt(directory, text.get(), DirectBuffer(env, buffer), capacity);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_unlinkAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jboolean isDirectory) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::unlinkAt(directory, text.get(), isDirectory == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_renameAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jlong targetDirectory,
    jobject targetName, jint targetLength, jboolean isExclusive) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        const Utf8Text targetText(DirectBuffer(env, targetName), targetLength);
        if (!text.isValid() || !targetText.isValid()) {
            return invalidText();
        }
        return EntryCalls::renameAt(directory, text.get(), targetDirectory, targetText.get(), isExclusive == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_accessAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jint mode) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::accessAt(directory, text.get(), mode);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_changeModeAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jint mode,
    jboolean isFollowingLinks) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::changeModeAt(directory, text.get(), mode, isFollowingLinks == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_changeOwnerAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jint user, jint group,
    jboolean isFollowingLinks) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        return EntryCalls::changeOwnerAt(directory, text.get(), user, group, isFollowingLinks == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_setTimesAt(
    JNIEnv* env, jclass /*type*/, jlong directory, jobject name, jint nameLength, jlong accessSeconds,
    jlong accessNanos, jlong modifiedSeconds, jlong modifiedNanos, jboolean isFollowingLinks) {
    return guarded([&]() -> jlong {
        const Utf8Text text(DirectBuffer(env, name), nameLength);
        if (!text.isValid()) {
            return invalidText();
        }
        const TimesRequest times{
            .accessSeconds = accessSeconds,
            .accessNanos = accessNanos,
            .modifiedSeconds = modifiedSeconds,
            .modifiedNanos = modifiedNanos,
        };
        return EntryCalls::setTimesAt(directory, text.get(), times, isFollowingLinks == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_openListing(JNIEnv* /*env*/,
                                                                                                  jclass /*type*/,
                                                                                                  jlong directory) {
    return Listing::open(directory);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_readListing(
    JNIEnv* env, jclass /*type*/, jlong listing, jobject buffer, jint capacity) {
    const auto found = Listing::table().find(listing);
    if (found == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return found->read(DirectBuffer(env, buffer), capacity);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_files_internal_jni_PosixEntriesNative_closeListing(JNIEnv* /*env*/,
                                                                                                   jclass /*type*/,
                                                                                                   jlong listing) {
    return Listing::close(listing);
}
