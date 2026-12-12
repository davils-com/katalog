#include "katalog/native/Utf8Text.h"

namespace katalog::native {

namespace {

constexpr jint maxBytes = 131'072;

}

Utf8Text::Utf8Text(const DirectBuffer& buffer, jint length) {
    if (length <= 0 || length > maxBytes) {
        return;
    }
    const auto bytes = buffer.bytes(length);
    if (bytes.data() == nullptr) {
        return;
    }
    text.assign(reinterpret_cast<const char*>(bytes.data()), bytes.size());
    valid = text.find('\0') == std::string::npos;
}

bool Utf8Text::isValid() const noexcept {
    return valid;
}

const char* Utf8Text::get() const noexcept {
    return text.c_str();
}

}
