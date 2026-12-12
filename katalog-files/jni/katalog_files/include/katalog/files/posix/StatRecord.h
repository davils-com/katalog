#pragma once

#include "katalog/native/DirectBuffer.h"

#include <jni.h>
#include <sys/stat.h>

namespace katalog::files::posix {

class StatRecord final {
public:
    static constexpr jlong size = 96;

    [[nodiscard]] static jlong written(const struct stat& info, const native::DirectBuffer& target) noexcept;
};

}
