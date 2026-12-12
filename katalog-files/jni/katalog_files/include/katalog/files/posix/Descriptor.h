#pragma once

#include "katalog/native/HandleTable.h"

#include <jni.h>
#include <memory>

namespace katalog::files::posix {

class Descriptor final {
public:
    static constexpr unsigned slotBits = 20U;
    static constexpr unsigned generationBits = 11U;

    using Table = native::HandleTable<Descriptor, slotBits, generationBits>;

    explicit Descriptor(int owned) noexcept;
    ~Descriptor();
    Descriptor(const Descriptor&) = delete;
    Descriptor& operator=(const Descriptor&) = delete;
    Descriptor(Descriptor&&) = delete;
    Descriptor& operator=(Descriptor&&) = delete;

    [[nodiscard]] int get() const noexcept;

    [[nodiscard]] static Table& table() noexcept;
    [[nodiscard]] static jlong registered(int value) noexcept;
    [[nodiscard]] static std::shared_ptr<Descriptor> find(jlong handle) noexcept;
    [[nodiscard]] static jlong close(jlong handle) noexcept;

private:
    int value;
};

}
