#include "katalog/files/posix/IoCalls.h"

#include "katalog/files/posix/Descriptor.h"
#include "katalog/files/posix/StatRecord.h"
#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <cerrno>
#include <cstdint>
#include <fcntl.h>
#include <memory>
#include <sys/stat.h>
#include <unistd.h>

namespace katalog::files::posix {

using native::DirectBuffer;
using native::NativeResult;

namespace {

#ifdef __APPLE__
constexpr int perOpenFileLock = 90;
#else
constexpr int perOpenFileLock = F_OFD_SETLK;
#endif

[[nodiscard]] jlong lastError() noexcept {
    return NativeResult::error(static_cast<std::uint32_t>(errno));
}

[[nodiscard]] jlong checked(int result) noexcept {
    if (result < 0) {
        return lastError();
    }
    return NativeResult::of(0U);
}

[[nodiscard]] jlong counted(ssize_t result) noexcept {
    if (result < 0) {
        return lastError();
    }
    return NativeResult::of(static_cast<std::uint64_t>(result));
}

[[nodiscard]] jlong badHandle() noexcept {
    return NativeResult::error(native::errors::badHandle);
}

[[nodiscard]] jlong invalid() noexcept {
    return NativeResult::error(native::errors::invalidArgument);
}

[[nodiscard]] short lockTypeOf(jint kind) noexcept {
    if (kind == IoCalls::shared) {
        return static_cast<short>(F_RDLCK);
    }
    return kind == IoCalls::exclusive ? static_cast<short>(F_WRLCK) : static_cast<short>(F_UNLCK);
}

[[nodiscard]] int synced(int descriptor, jint kind) noexcept {
#ifdef __APPLE__
    if (kind == IoCalls::syncMedium) {
        return ::fcntl(descriptor, F_FULLFSYNC);
    }
    return ::fsync(descriptor);
#else
    if (kind == IoCalls::syncMedium) {
        errno = ENOTSUP;
        return -1;
    }
    return kind == IoCalls::syncData ? ::fdatasync(descriptor) : ::fsync(descriptor);
#endif
}

}

jlong IoCalls::stat(jlong handle, const DirectBuffer& target) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr || !target.fits(StatRecord::size)) {
        return file == nullptr ? badHandle() : invalid();
    }
    struct stat info{};
    if (::fstat(file->get(), &info) < 0) {
        return lastError();
    }
    return StatRecord::written(info, target);
}

jlong IoCalls::read(jlong handle, jlong position, const DirectBuffer& target, jint length) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr || position < 0 || length <= 0 || !target.fits(length)) {
        return file == nullptr ? badHandle() : invalid();
    }
    const auto bytes = target.bytes(length);
    return counted(::pread(file->get(), bytes.data(), bytes.size(), static_cast<off_t>(position)));
}

jlong IoCalls::write(jlong handle, jlong position, const DirectBuffer& source, jint length) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr || position < 0 || length <= 0 || !source.fits(length)) {
        return file == nullptr ? badHandle() : invalid();
    }
    const auto bytes = source.bytes(length);
    return counted(::pwrite(file->get(), bytes.data(), bytes.size(), static_cast<off_t>(position)));
}

jlong IoCalls::append(jlong handle, const DirectBuffer& source, jint length) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr || length <= 0 || !source.fits(length)) {
        return file == nullptr ? badHandle() : invalid();
    }
    const auto bytes = source.bytes(length);
    return counted(::write(file->get(), bytes.data(), bytes.size()));
}

jlong IoCalls::truncate(jlong handle, jlong size) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr || size < 0) {
        return file == nullptr ? badHandle() : invalid();
    }
    return checked(::ftruncate(file->get(), static_cast<off_t>(size)));
}

jlong IoCalls::changeMode(jlong handle, jint mode) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr) {
        return badHandle();
    }
    return checked(::fchmod(file->get(), static_cast<mode_t>(mode)));
}

jlong IoCalls::sync(jlong handle, jint kind) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    if (file == nullptr || kind < syncData || kind > syncMedium) {
        return file == nullptr ? badHandle() : invalid();
    }
    return checked(synced(file->get(), kind));
}

jlong IoCalls::lock(jlong handle, bool isPerOpenFile, jint kind, jlong position, jlong size) noexcept {
    const std::shared_ptr<Descriptor> file = Descriptor::find(handle);
    const bool isUsable = kind >= unlocked && kind <= exclusive && position >= 0 && size >= 0;
    if (file == nullptr || !isUsable) {
        return file == nullptr ? badHandle() : invalid();
    }
    struct flock request{};
    request.l_type = lockTypeOf(kind);
    request.l_whence = SEEK_SET;
    request.l_start = static_cast<off_t>(position);
    request.l_len = static_cast<off_t>(size);
    request.l_pid = 0;
    return checked(::fcntl(file->get(), isPerOpenFile ? perOpenFileLock : F_SETLK, &request));
}

}
