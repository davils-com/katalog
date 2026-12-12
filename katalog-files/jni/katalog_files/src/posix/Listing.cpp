#include "katalog/files/posix/Listing.h"

#include "katalog/files/posix/Descriptor.h"
#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <cerrno>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <iterator>
#include <memory>
#include <span>
#include <unistd.h>

namespace katalog::files::posix {

using native::DirectBuffer;
using native::HandleTable;
using native::NativeResult;

namespace {

[[nodiscard]] bool fits(std::size_t used, const std::string& name, std::size_t capacity) noexcept {
    return used + name.size() + 1U <= capacity;
}

void copied(std::span<std::byte> target, std::size_t used, const std::string& name) noexcept {
    std::memcpy(target.subspan(used, name.size()).data(), name.data(), name.size());
    target[used + name.size()] = std::byte{0};
}

}

Listing::Listing(DIR* owned) noexcept : stream(owned) {}

Listing::~Listing() {
    if (stream != nullptr) {
        static_cast<void>(::closedir(stream));
    }
}

jlong Listing::open(jlong directory) noexcept {
    const std::shared_ptr<Descriptor> parent = Descriptor::find(directory);
    if (parent == nullptr) {
        return NativeResult::error(native::errors::badHandle);
    }
    const int copy = ::dup(parent->get());
    if (copy < 0) {
        return NativeResult::error(static_cast<std::uint32_t>(errno));
    }
    DIR* const opened = ::fdopendir(copy);
    if (opened == nullptr) {
        const int failure = errno;
        static_cast<void>(::close(copy));
        return NativeResult::error(static_cast<std::uint32_t>(failure));
    }
    ::rewinddir(opened);
    try {
        auto listing = std::make_shared<Listing>(opened);
        const auto id = table().insert(std::move(listing));
        if (!id.has_value()) {
            return NativeResult::error(native::errors::tooManyHandles);
        }
        return *id;
    } catch (...) {
        static_cast<void>(::closedir(opened));
        return NativeResult::error(native::errors::outOfMemory);
    }
}

jlong Listing::close(jlong handle) noexcept {
    const std::shared_ptr<Listing> removed = table().remove(handle);
    if (removed == nullptr) {
        return NativeResult::error(native::errors::badHandle);
    }
    return NativeResult::of(0U);
}

HandleTable<Listing>& Listing::table() noexcept {
    static HandleTable<Listing> listings;
    return listings;
}

jlong Listing::read(const DirectBuffer& target, jint capacity) noexcept {
    const std::scoped_lock lock(reading);
    if (capacity <= 0 || !target.fits(capacity)) {
        return NativeResult::error(native::errors::invalidArgument);
    }
    const auto bytes = target.bytes(capacity);
    const auto limit = static_cast<std::size_t>(capacity);
    std::size_t used = 0;
    try {
        while (true) {
            if (!hasPending) {
                errno = 0;
                const dirent* const entry = ::readdir(stream);
                if (entry == nullptr) {
                    const int failure = errno;
                    return failure == 0 ? NativeResult::of(used)
                                        : NativeResult::error(static_cast<std::uint32_t>(failure));
                }
                pending.assign(std::data(entry->d_name));
                hasPending = true;
            }
            if (!fits(used, pending, limit)) {
                return used == 0U ? NativeResult::error(ENAMETOOLONG) : NativeResult::of(used);
            }
            copied(bytes, used, pending);
            used += pending.size() + 1U;
            hasPending = false;
        }
    } catch (...) {
        return NativeResult::error(native::errors::outOfMemory);
    }
}

}
