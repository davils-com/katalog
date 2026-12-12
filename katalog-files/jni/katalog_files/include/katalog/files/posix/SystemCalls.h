#pragma once

#include "katalog/native/DirectBuffer.h"

#include <jni.h>

namespace katalog::files::posix {

class SystemCalls final {
public:
    [[nodiscard]] static jlong userId(const char* name) noexcept;
    [[nodiscard]] static jlong groupId(const char* name) noexcept;
    [[nodiscard]] static jlong userName(jint user, const native::DirectBuffer& target, jint capacity) noexcept;
    [[nodiscard]] static jlong groupName(jint group, const native::DirectBuffer& target, jint capacity) noexcept;
};

}
