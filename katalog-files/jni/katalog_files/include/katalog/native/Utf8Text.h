#pragma once

#include "katalog/native/DirectBuffer.h"

#include <jni.h>
#include <string>

namespace katalog::native {

class Utf8Text final {
public:
    Utf8Text(const DirectBuffer& buffer, jint length);

    [[nodiscard]] bool isValid() const noexcept;
    [[nodiscard]] const char* get() const noexcept;

private:
    std::string text;
    bool valid = false;
};

}
