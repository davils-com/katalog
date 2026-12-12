#pragma once

#ifdef __linux__

#include "katalog/native/DirectBuffer.h"

#include <jni.h>

namespace katalog::files::posix {

class InotifyCalls final {
public:
    [[nodiscard]] static jlong open() noexcept;
    [[nodiscard]] static jlong add(jlong handle, const char* path, jint mask) noexcept;
    [[nodiscard]] static jlong wait(jlong handle, jint timeoutMillis) noexcept;
    [[nodiscard]] static jlong read(jlong handle, const native::DirectBuffer& target, jint capacity) noexcept;
};

}

#endif
