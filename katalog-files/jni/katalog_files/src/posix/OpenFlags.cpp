#include "katalog/files/posix/OpenFlags.h"

#include <fcntl.h>

namespace katalog::files::posix {

namespace {

[[nodiscard]] int accessOf(jint flags) noexcept {
    const bool isReading = (flags & OpenFlags::read) != 0;
    const bool isWriting = (flags & OpenFlags::write) != 0;
    if (isReading && isWriting) {
        return O_RDWR;
    }
    return isWriting ? O_WRONLY : O_RDONLY;
}

[[nodiscard]] int optionOf(jint flags, jint flag, int value) noexcept {
    return (flags & flag) != 0 ? value : 0;
}

}

int OpenFlags::nativeOf(jint flags) noexcept {
    if ((flags & ~all) != 0) {
        return -1;
    }
    return accessOf(flags) | O_CLOEXEC | optionOf(flags, append, O_APPEND) | optionOf(flags, create, O_CREAT) |
           optionOf(flags, exclusive, O_EXCL) | optionOf(flags, truncate, O_TRUNC) | optionOf(flags, sync, O_SYNC) |
           optionOf(flags, dataSync, O_DSYNC) | optionOf(flags, noFollow, O_NOFOLLOW) |
           optionOf(flags, directory, O_DIRECTORY);
}

}
