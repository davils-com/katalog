#pragma once

#include "katalog/native/DirectBuffer.h"
#include "katalog/native/HandleTable.h"

#include <dirent.h>
#include <jni.h>
#include <mutex>
#include <string>

namespace katalog::files::posix {

class Listing final {
public:
    explicit Listing(DIR* owned) noexcept;
    ~Listing();
    Listing(const Listing&) = delete;
    Listing& operator=(const Listing&) = delete;
    Listing(Listing&&) = delete;
    Listing& operator=(Listing&&) = delete;

    [[nodiscard]] jlong read(const native::DirectBuffer& target, jint capacity) noexcept;

    [[nodiscard]] static jlong open(jlong directory) noexcept;
    [[nodiscard]] static jlong close(jlong handle) noexcept;
    [[nodiscard]] static native::HandleTable<Listing>& table() noexcept;

private:
    DIR* stream;
    std::string pending;
    bool hasPending = false;
    std::mutex reading;
};

}
