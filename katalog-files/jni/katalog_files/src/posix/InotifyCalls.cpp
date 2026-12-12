#ifdef __linux__

#include "katalog/files/posix/InotifyCalls.h"

#include "katalog/files/posix/Descriptor.h"
#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <cerrno>
#include <cstdint>
#include <memory>
#include <poll.h>
#include <sys/inotify.h>
#include <unistd.h>

namespace katalog::files::posix {

using native::DirectBuffer;
using native::NativeResult;

namespace {

[[nodiscard]] jlong lastError() noexcept {
    return NativeResult::error(static_cast<std::uint32_t>(errno));
}

[[nodiscard]] jlong badHandle() noexcept {
    return NativeResult::error(native::errors::badHandle);
}

}

jlong InotifyCalls::open() noexcept {
    const int descriptor = ::inotify_init1(IN_NONBLOCK | IN_CLOEXEC);
    if (descriptor < 0) {
        return lastError();
    }
    return Descriptor::registered(descriptor);
}

jlong InotifyCalls::add(jlong handle, const char* path, jint mask) noexcept {
    const std::shared_ptr<Descriptor> watch = Descriptor::find(handle);
    if (watch == nullptr) {
        return badHandle();
    }
    const int added = ::inotify_add_watch(watch->get(), path, static_cast<std::uint32_t>(mask));
    if (added < 0) {
        return lastError();
    }
    return NativeResult::of(static_cast<std::uint64_t>(added));
}

jlong InotifyCalls::wait(jlong handle, jint timeoutMillis) noexcept {
    const std::shared_ptr<Descriptor> watch = Descriptor::find(handle);
    if (watch == nullptr || timeoutMillis < 0) {
        return watch == nullptr ? badHandle() : NativeResult::error(native::errors::invalidArgument);
    }
    struct pollfd watched{};
    watched.fd = watch->get();
    watched.events = POLLIN;
    const int ready = ::poll(&watched, 1, timeoutMillis);
    if (ready < 0) {
        return lastError();
    }
    return NativeResult::of(static_cast<std::uint64_t>(ready));
}

jlong InotifyCalls::read(jlong handle, const DirectBuffer& target, jint capacity) noexcept {
    const std::shared_ptr<Descriptor> watch = Descriptor::find(handle);
    if (watch == nullptr || capacity <= 0 || !target.fits(capacity)) {
        return watch == nullptr ? badHandle() : NativeResult::error(native::errors::invalidArgument);
    }
    const auto bytes = target.bytes(capacity);
    const ssize_t read = ::read(watch->get(), bytes.data(), bytes.size());
    if (read < 0) {
        return lastError();
    }
    return NativeResult::of(static_cast<std::uint64_t>(read));
}

}

#endif
