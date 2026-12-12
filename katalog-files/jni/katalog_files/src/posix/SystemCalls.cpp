#include "katalog/files/posix/SystemCalls.h"

#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"

#include <cerrno>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <grp.h>
#include <pwd.h>
#include <string_view>
#include <vector>

namespace katalog::files::posix {

using native::DirectBuffer;
using native::guarded;
using native::NativeResult;

namespace {

constexpr std::size_t nameBuffer = 16'384;

[[nodiscard]] jlong found(int code, bool isFound, std::uint64_t value) noexcept {
    if (code != 0) {
        return NativeResult::error(static_cast<std::uint32_t>(code));
    }
    return isFound ? NativeResult::of(value) : NativeResult::error(ENOENT);
}

[[nodiscard]] jlong textOf(int code, const char* name, const DirectBuffer& target, jint capacity) noexcept {
    if (code != 0 || name == nullptr) {
        return NativeResult::error(code != 0 ? static_cast<std::uint32_t>(code) : ENOENT);
    }
    const std::string_view text(name);
    if (capacity <= 0 || !target.fits(capacity) || text.size() > static_cast<std::size_t>(capacity)) {
        return NativeResult::error(native::errors::invalidArgument);
    }
    std::memcpy(target.bytes(capacity).data(), text.data(), text.size());
    return NativeResult::of(text.size());
}

}

jlong SystemCalls::userId(const char* name) noexcept {
    return guarded([&]() -> jlong {
        std::vector<char> buffer(nameBuffer);
        struct passwd entry{};
        struct passwd* result = nullptr;
        const int code = ::getpwnam_r(name, &entry, buffer.data(), buffer.size(), &result);
        return found(code, result != nullptr, result == nullptr ? 0U : result->pw_uid);
    });
}

jlong SystemCalls::groupId(const char* name) noexcept {
    return guarded([&]() -> jlong {
        std::vector<char> buffer(nameBuffer);
        struct group entry{};
        struct group* result = nullptr;
        const int code = ::getgrnam_r(name, &entry, buffer.data(), buffer.size(), &result);
        return found(code, result != nullptr, result == nullptr ? 0U : result->gr_gid);
    });
}

jlong SystemCalls::userName(jint user, const DirectBuffer& target, jint capacity) noexcept {
    return guarded([&]() -> jlong {
        std::vector<char> buffer(nameBuffer);
        struct passwd entry{};
        struct passwd* result = nullptr;
        const int code = ::getpwuid_r(static_cast<uid_t>(user), &entry, buffer.data(), buffer.size(), &result);
        return textOf(code, result == nullptr ? nullptr : result->pw_name, target, capacity);
    });
}

jlong SystemCalls::groupName(jint group, const DirectBuffer& target, jint capacity) noexcept {
    return guarded([&]() -> jlong {
        std::vector<char> buffer(nameBuffer);
        struct group entry{};
        struct group* result = nullptr;
        const int code = ::getgrgid_r(static_cast<gid_t>(group), &entry, buffer.data(), buffer.size(), &result);
        return textOf(code, result == nullptr ? nullptr : result->gr_name, target, capacity);
    });
}

}
