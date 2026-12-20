#pragma once

#include "katalog/native/DirectBuffer.h"

#include <jni.h>

namespace katalog::files::posix {

struct TimesRequest final {
    jlong accessSeconds;
    jlong accessNanos;
    jlong modifiedSeconds;
    jlong modifiedNanos;
};

class EntryCalls final {
public:
    [[nodiscard]] static jlong openDirectory(const char* path) noexcept;

    [[nodiscard]] static jlong searchDirectory(const char* path) noexcept;
    [[nodiscard]] static jlong openAt(jlong directory, const char* name, jint flags, jint mode) noexcept;
    [[nodiscard]] static jlong statAt(jlong directory, const char* name, bool isFollowingLinks,
                                      const native::DirectBuffer& target) noexcept;
    [[nodiscard]] static jlong makeDirectoryAt(jlong directory, const char* name, jint mode) noexcept;
    [[nodiscard]] static jlong symbolicLinkAt(const char* target, jlong directory, const char* name) noexcept;
    [[nodiscard]] static jlong linkAt(jlong sourceDirectory, const char* sourceName, jlong directory,
                                      const char* name) noexcept;
    [[nodiscard]] static jlong readLinkAt(jlong directory, const char* name, const native::DirectBuffer& target,
                                          jint capacity) noexcept;
    [[nodiscard]] static jlong unlinkAt(jlong directory, const char* name, bool isDirectory) noexcept;
    [[nodiscard]] static jlong renameAt(jlong directory, const char* name, jlong targetDirectory,
                                        const char* targetName, bool isExclusive) noexcept;
    [[nodiscard]] static jlong accessAt(jlong directory, const char* name, jint mode) noexcept;
    [[nodiscard]] static jlong changeModeAt(jlong directory, const char* name, jint mode,
                                            bool isFollowingLinks) noexcept;
    [[nodiscard]] static jlong changeOwnerAt(jlong directory, const char* name, jint user, jint group,
                                             bool isFollowingLinks) noexcept;
    [[nodiscard]] static jlong setTimesAt(jlong directory, const char* name, const TimesRequest& times,
                                          bool isFollowingLinks) noexcept;
};

}
