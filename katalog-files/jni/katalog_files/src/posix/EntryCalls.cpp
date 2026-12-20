#include "katalog/files/posix/EntryCalls.h"

#include "katalog/files/posix/Descriptor.h"
#include "katalog/files/posix/OpenFlags.h"
#include "katalog/files/posix/StatRecord.h"
#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <array>
#include <cerrno>
#include <cstdint>
#include <cstdio>
#include <fcntl.h>
#include <memory>
#include <sys/stat.h>
#include <unistd.h>

namespace katalog::files::posix {

using native::DirectBuffer;
using native::NativeResult;

namespace {

constexpr jint accessRead = 0x1;
constexpr jint accessWrite = 0x2;
constexpr jint accessExecute = 0x4;
constexpr jint accessModes = accessRead | accessWrite | accessExecute;
constexpr jlong omitted = -1;
constexpr int directoryFlags = O_RDONLY | O_DIRECTORY | O_CLOEXEC;

#ifdef __APPLE__
constexpr int searchFlags = O_SEARCH | O_DIRECTORY | O_CLOEXEC;
constexpr unsigned int exclusiveRename = RENAME_EXCL;
#else
constexpr int searchFlags = O_PATH | O_DIRECTORY | O_CLOEXEC;
constexpr unsigned int exclusiveRename = RENAME_NOREPLACE;
#endif

class Resolved final {
public:
    explicit Resolved(jlong handle) noexcept : holder(Descriptor::find(handle)) {}

    [[nodiscard]] bool isValid() const noexcept {
        return holder != nullptr;
    }

    [[nodiscard]] int get() const noexcept {
        return holder == nullptr ? -1 : holder->get();
    }

private:
    std::shared_ptr<Descriptor> holder;
};

[[nodiscard]] jlong lastError() noexcept {
    return NativeResult::error(static_cast<std::uint32_t>(errno));
}

[[nodiscard]] jlong checked(int result) noexcept {
    if (result < 0) {
        return lastError();
    }
    return NativeResult::of(0U);
}

[[nodiscard]] jlong badHandle() noexcept {
    return NativeResult::error(native::errors::badHandle);
}

[[nodiscard]] int linkFlags(bool isFollowingLinks) noexcept {
    return isFollowingLinks ? 0 : AT_SYMLINK_NOFOLLOW;
}

[[nodiscard]] int accessBits(jint mode) noexcept {
    int bits = F_OK;
    if ((mode & accessRead) != 0) {
        bits |= R_OK;
    }
    if ((mode & accessWrite) != 0) {
        bits |= W_OK;
    }
    if ((mode & accessExecute) != 0) {
        bits |= X_OK;
    }
    return bits;
}

[[nodiscard]] struct timespec timeOf(jlong seconds, jlong nanos) noexcept {
    struct timespec time{};
    time.tv_sec = static_cast<time_t>(seconds);
    time.tv_nsec = nanos == omitted ? UTIME_OMIT : static_cast<long>(nanos);
    return time;
}

[[nodiscard]] jlong opened(int directory, const char* name, int flags, jint mode) noexcept {
    const int descriptor = ::openat(directory, name, flags, static_cast<mode_t>(mode));
    if (descriptor < 0) {
        return lastError();
    }
    return Descriptor::registered(descriptor);
}

}

jlong EntryCalls::openDirectory(const char* path) noexcept {
    return opened(AT_FDCWD, path, directoryFlags, 0);
}

jlong EntryCalls::searchDirectory(const char* path) noexcept {
    return opened(AT_FDCWD, path, searchFlags, 0);
}

jlong EntryCalls::openAt(jlong directory, const char* name, jint flags, jint mode) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    const int native = OpenFlags::nativeOf(flags);
    if (native < 0) {
        return NativeResult::error(native::errors::invalidArgument);
    }
    return opened(parent.get(), name, native, mode);
}

jlong EntryCalls::statAt(jlong directory, const char* name, bool isFollowingLinks,
                         const DirectBuffer& target) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid() || !target.fits(StatRecord::size)) {
        return parent.isValid() ? NativeResult::error(native::errors::invalidArgument) : badHandle();
    }
    struct stat info{};
    if (::fstatat(parent.get(), name, &info, linkFlags(isFollowingLinks)) < 0) {
        return lastError();
    }
    return StatRecord::written(info, target);
}

jlong EntryCalls::makeDirectoryAt(jlong directory, const char* name, jint mode) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    return checked(::mkdirat(parent.get(), name, static_cast<mode_t>(mode)));
}

jlong EntryCalls::symbolicLinkAt(const char* target, jlong directory, const char* name) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    return checked(::symlinkat(target, parent.get(), name));
}

jlong EntryCalls::linkAt(jlong sourceDirectory, const char* sourceName, jlong directory, const char* name) noexcept {
    const Resolved source(sourceDirectory);
    const Resolved parent(directory);
    if (!source.isValid() || !parent.isValid()) {
        return badHandle();
    }
    return checked(::linkat(source.get(), sourceName, parent.get(), name, 0));
}

jlong EntryCalls::readLinkAt(jlong directory, const char* name, const DirectBuffer& target, jint capacity) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid() || capacity <= 0 || !target.fits(capacity)) {
        return parent.isValid() ? NativeResult::error(native::errors::invalidArgument) : badHandle();
    }
    const auto bytes = target.bytes(capacity);
    const ssize_t read =
        ::readlinkat(parent.get(), name, reinterpret_cast<char*>(bytes.data()), static_cast<std::size_t>(capacity));
    if (read < 0) {
        return lastError();
    }
    return NativeResult::of(static_cast<std::uint64_t>(read));
}

jlong EntryCalls::unlinkAt(jlong directory, const char* name, bool isDirectory) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    return checked(::unlinkat(parent.get(), name, isDirectory ? AT_REMOVEDIR : 0));
}

jlong EntryCalls::renameAt(jlong directory, const char* name, jlong targetDirectory, const char* targetName,
                           bool isExclusive) noexcept {
    const Resolved source(directory);
    const Resolved target(targetDirectory);
    if (!source.isValid() || !target.isValid()) {
        return badHandle();
    }
    const unsigned int flags = isExclusive ? exclusiveRename : 0U;
#ifdef __APPLE__
    return checked(::renameatx_np(source.get(), name, target.get(), targetName, flags));
#else
    return checked(::renameat2(source.get(), name, target.get(), targetName, flags));
#endif
}

jlong EntryCalls::accessAt(jlong directory, const char* name, jint mode) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid() || (mode & ~accessModes) != 0) {
        return parent.isValid() ? NativeResult::error(native::errors::invalidArgument) : badHandle();
    }
    return checked(::faccessat(parent.get(), name, accessBits(mode), 0));
}

jlong EntryCalls::changeModeAt(jlong directory, const char* name, jint mode, bool isFollowingLinks) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    return checked(::fchmodat(parent.get(), name, static_cast<mode_t>(mode), linkFlags(isFollowingLinks)));
}

jlong EntryCalls::changeOwnerAt(jlong directory, const char* name, jint user, jint group,
                                bool isFollowingLinks) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    return checked(::fchownat(parent.get(), name, static_cast<uid_t>(user), static_cast<gid_t>(group),
                              linkFlags(isFollowingLinks)));
}

jlong EntryCalls::setTimesAt(jlong directory, const char* name, const TimesRequest& times,
                             bool isFollowingLinks) noexcept {
    const Resolved parent(directory);
    if (!parent.isValid()) {
        return badHandle();
    }
    const std::array<struct timespec, 2> values{
        timeOf(times.accessSeconds, times.accessNanos),
        timeOf(times.modifiedSeconds, times.modifiedNanos),
    };
    return checked(::utimensat(parent.get(), name, values.data(), linkFlags(isFollowingLinks)));
}

}
