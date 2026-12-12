#include "katalog/files/posix/StatRecord.h"

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <bit>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <span>

namespace katalog::files::posix {

using native::DirectBuffer;
using native::NativeResult;

static_assert(std::endian::native == std::endian::little);

namespace {

constexpr std::size_t modeOffset = 0U;
constexpr std::size_t userOffset = 4U;
constexpr std::size_t groupOffset = 8U;
constexpr std::size_t sizeOffset = 16U;
constexpr std::size_t modifiedOffset = 24U;
constexpr std::size_t accessOffset = 40U;
constexpr std::size_t deviceOffset = 72U;
constexpr std::size_t inodeOffset = 80U;
constexpr std::size_t linksOffset = 88U;
#ifdef __APPLE__
constexpr std::size_t flagsOffset = 12U;
constexpr std::size_t creationOffset = 56U;
constexpr std::uint32_t hasCreation = 0x1U;
#endif

template <typename Value> void put(std::span<std::byte> target, std::size_t offset, Value value) noexcept {
    std::memcpy(target.subspan(offset, sizeof(Value)).data(), &value, sizeof(Value));
}

void putTime(std::span<std::byte> target, std::size_t offset, const struct timespec& time) noexcept {
    put(target, offset, static_cast<std::int64_t>(time.tv_sec));
    put(target, offset + sizeof(std::int64_t), static_cast<std::int64_t>(time.tv_nsec));
}

}

jlong StatRecord::written(const struct stat& info, const DirectBuffer& target) noexcept {
    if (!target.fits(size)) {
        return NativeResult::error(native::errors::invalidArgument);
    }
    const auto bytes = target.bytes(size);
    std::memset(bytes.data(), 0, bytes.size());
    put(bytes, modeOffset, static_cast<std::uint32_t>(info.st_mode));
    put(bytes, userOffset, static_cast<std::uint32_t>(info.st_uid));
    put(bytes, groupOffset, static_cast<std::uint32_t>(info.st_gid));
    put(bytes, sizeOffset, static_cast<std::int64_t>(info.st_size));
    put(bytes, deviceOffset, static_cast<std::uint64_t>(info.st_dev));
    put(bytes, inodeOffset, static_cast<std::uint64_t>(info.st_ino));
    put(bytes, linksOffset, static_cast<std::uint64_t>(info.st_nlink));
#ifdef __APPLE__
    put(bytes, flagsOffset, hasCreation);
    putTime(bytes, modifiedOffset, info.st_mtimespec);
    putTime(bytes, accessOffset, info.st_atimespec);
    putTime(bytes, creationOffset, info.st_birthtimespec);
#else
    putTime(bytes, modifiedOffset, info.st_mtim);
    putTime(bytes, accessOffset, info.st_atim);
#endif
    return NativeResult::of(static_cast<std::uint64_t>(size));
}

}
