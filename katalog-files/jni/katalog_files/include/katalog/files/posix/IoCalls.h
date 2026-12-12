#pragma once

#include "katalog/native/DirectBuffer.h"

#include <jni.h>

namespace katalog::files::posix {

class IoCalls final {
public:
    static constexpr jint syncData = 0;
    static constexpr jint syncMetadata = 1;
    static constexpr jint syncMedium = 2;
    static constexpr jint unlocked = 0;
    static constexpr jint shared = 1;
    static constexpr jint exclusive = 2;

    [[nodiscard]] static jlong stat(jlong handle, const native::DirectBuffer& target) noexcept;
    [[nodiscard]] static jlong read(jlong handle, jlong position, const native::DirectBuffer& target,
                                    jint length) noexcept;
    [[nodiscard]] static jlong write(jlong handle, jlong position, const native::DirectBuffer& source,
                                     jint length) noexcept;
    [[nodiscard]] static jlong append(jlong handle, const native::DirectBuffer& source, jint length) noexcept;
    [[nodiscard]] static jlong truncate(jlong handle, jlong size) noexcept;
    [[nodiscard]] static jlong changeMode(jlong handle, jint mode) noexcept;
    [[nodiscard]] static jlong sync(jlong handle, jint kind) noexcept;
    [[nodiscard]] static jlong lock(jlong handle, bool isPerOpenFile, jint kind, jlong position, jlong size) noexcept;
};

}
