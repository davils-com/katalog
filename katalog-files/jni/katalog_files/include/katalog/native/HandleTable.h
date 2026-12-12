/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

#pragma once

#include <cstddef>
#include <cstdint>
#include <jni.h>
#include <memory>
#include <mutex>
#include <optional>
#include <utility>
#include <vector>

namespace katalog::native {

inline constexpr unsigned defaultSlotBits = 24U;
inline constexpr unsigned defaultGenerationBits = 31U;
inline constexpr unsigned maxSlotBits = 20U;

template <typename Resource, unsigned SlotBits = defaultSlotBits, unsigned GenerationBits = defaultGenerationBits>
class HandleTable final {
public:
    [[nodiscard]] std::optional<jlong> insert(std::shared_ptr<Resource> resource) noexcept {
        try {
            const std::scoped_lock lock(mutex);
            if (freeSlots.empty() && !grow()) {
                return std::nullopt;
            }
            const std::size_t slot = freeSlots.back();
            freeSlots.pop_back();
            slots[slot].resource = std::move(resource);
            return encode(slot, slots[slot].generation);
        } catch (...) {
            return std::nullopt;
        }
    }

    [[nodiscard]] std::shared_ptr<Resource> find(jlong handle) const noexcept {
        const std::scoped_lock lock(mutex);
        const std::optional<std::size_t> slot = slotOf(handle);
        if (!slot.has_value()) {
            return nullptr;
        }
        return slots[*slot].resource;
    }

    [[nodiscard]] std::shared_ptr<Resource> remove(jlong handle) noexcept {
        const std::scoped_lock lock(mutex);
        const std::optional<std::size_t> slot = slotOf(handle);
        if (!slot.has_value()) {
            return nullptr;
        }
        Slot& entry = slots[*slot];
        std::shared_ptr<Resource> removed = std::move(entry.resource);
        entry.resource.reset();
        entry.generation = nextGeneration(entry.generation);
        freeSlots.push_back(*slot);
        return removed;
    }

private:
    struct Slot final {
        std::uint32_t generation = 1;
        std::shared_ptr<Resource> resource;
    };

    static_assert(SlotBits >= 1U && SlotBits <= defaultSlotBits);
    static_assert(GenerationBits >= 1U && GenerationBits <= defaultGenerationBits);

    static constexpr unsigned slotBits = SlotBits;
    static constexpr std::uint64_t slotMask = (std::uint64_t{1} << slotBits) - 1U;
    static constexpr std::size_t maxSlots = std::size_t{1} << (slotBits < maxSlotBits ? slotBits : maxSlotBits);
    static constexpr std::uint32_t generationMask =
        static_cast<std::uint32_t>((std::uint64_t{1} << GenerationBits) - 1U);

    [[nodiscard]] bool grow() {
        if (slots.size() >= maxSlots) {
            return false;
        }
        slots.emplace_back();
        freeSlots.reserve(slots.size());
        freeSlots.push_back(slots.size() - 1U);
        return true;
    }

    [[nodiscard]] std::optional<std::size_t> slotOf(jlong handle) const noexcept {
        if (handle <= 0) {
            return std::nullopt;
        }
        const auto value = static_cast<std::uint64_t>(handle);
        const auto slot = static_cast<std::size_t>(value & slotMask);
        const auto generation = static_cast<std::uint32_t>(value >> slotBits);
        const bool isCurrent =
            slot < slots.size() && slots[slot].generation == generation && slots[slot].resource != nullptr;
        if (!isCurrent) {
            return std::nullopt;
        }
        return slot;
    }

    [[nodiscard]] static jlong encode(std::size_t slot, std::uint32_t generation) noexcept {
        return static_cast<jlong>((std::uint64_t{generation} << slotBits) | std::uint64_t{slot});
    }

    [[nodiscard]] static std::uint32_t nextGeneration(std::uint32_t generation) noexcept {
        const std::uint32_t next = (generation + 1U) & generationMask;
        return next == 0U ? 1U : next;
    }

    mutable std::mutex mutex;
    std::vector<Slot> slots;
    std::vector<std::size_t> freeSlots;
};

}
