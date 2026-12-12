#pragma once

#include <jni.h>

namespace katalog::files::posix {

class OpenFlags final {
public:
    static constexpr jint read = 0x1;
    static constexpr jint write = 0x2;
    static constexpr jint append = 0x4;
    static constexpr jint create = 0x8;
    static constexpr jint exclusive = 0x10;
    static constexpr jint truncate = 0x20;
    static constexpr jint sync = 0x40;
    static constexpr jint dataSync = 0x80;
    static constexpr jint noFollow = 0x100;
    static constexpr jint directory = 0x200;
    static constexpr jint all = 0x3FF;

    [[nodiscard]] static int nativeOf(jint flags) noexcept;
};

}
