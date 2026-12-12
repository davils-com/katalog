#include "katalog/files/posix/Descriptor.h"

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <unistd.h>

namespace katalog::files::posix {

using native::NativeResult;

Descriptor::Descriptor(int owned) noexcept : value(owned) {}

Descriptor::~Descriptor() {
    if (value >= 0) {
        static_cast<void>(::close(value));
    }
}

int Descriptor::get() const noexcept {
    return value;
}

Descriptor::Table& Descriptor::table() noexcept {
    static Table descriptors;
    return descriptors;
}

jlong Descriptor::registered(int value) noexcept {
    try {
        auto descriptor = std::make_shared<Descriptor>(value);
        const auto id = table().insert(std::move(descriptor));
        if (!id.has_value()) {
            return NativeResult::error(native::errors::tooManyHandles);
        }
        return *id;
    } catch (...) {
        static_cast<void>(::close(value));
        return NativeResult::error(native::errors::outOfMemory);
    }
}

std::shared_ptr<Descriptor> Descriptor::find(jlong handle) noexcept {
    return table().find(handle);
}

jlong Descriptor::close(jlong handle) noexcept {
    const std::shared_ptr<Descriptor> removed = table().remove(handle);
    if (removed == nullptr) {
        return NativeResult::error(native::errors::badHandle);
    }
    return NativeResult::of(0U);
}

}
