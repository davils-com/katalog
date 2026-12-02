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

#include "katalog/filesystem/local/darwin/EventQueue.h"

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <chrono>
#include <cstring>

namespace katalog::filesystem::local::darwin {

using native::NativeResult;

namespace {

constexpr std::uint32_t userDropped = 0x00000002U;
constexpr std::size_t alignment = 8U;
constexpr std::size_t header = 16U;
constexpr std::size_t lengthOffset = 4U;
constexpr std::size_t eventIdOffset = 8U;

[[nodiscard]] std::size_t aligned(std::size_t size) noexcept {
    return (size + alignment - 1U) / alignment * alignment;
}

}

EventQueue::EventQueue(std::size_t limit) noexcept : capacity(limit) {}

std::vector<std::byte> EventQueue::encode(std::uint32_t flags, std::uint64_t eventId, std::string_view path) {
    const auto pathLength = static_cast<std::uint32_t>(path.size());
    std::vector<std::byte> record(aligned(header + path.size()), std::byte{0});
    const std::span<std::byte> view(record);
    std::memcpy(view.data(), &flags, sizeof(flags));
    std::memcpy(view.subspan(lengthOffset).data(), &pathLength, sizeof(pathLength));
    std::memcpy(view.subspan(eventIdOffset).data(), &eventId, sizeof(eventId));
    std::memcpy(view.subspan(header).data(), path.data(), path.size());
    return record;
}

void EventQueue::push(std::uint32_t flags, std::uint64_t eventId, std::string_view path) noexcept {
    const std::scoped_lock lock(mutex);
    try {
        auto record = encode(flags, eventId, path);
        if (bytes + record.size() > capacity) {
            isOverflowed = true;
        }
        if (!isOverflowed) {
            bytes += record.size();
            pending.push_back(std::move(record));
        }
    } catch (...) {
        isOverflowed = true;
    }
    available.notify_all();
}

jlong EventQueue::drain(std::span<std::byte> target, jint timeoutMillis) noexcept {
    std::unique_lock lock(mutex);
    available.wait_for(lock, std::chrono::milliseconds(timeoutMillis), [this] { return hasWork(); });
    if (isCancelled) {
        return NativeResult::error(native::errors::cancelled);
    }
    if (isOverflowed && pending.empty()) {
        try {
            auto dropped = encode(userDropped, 0U, {});
            bytes += dropped.size();
            pending.push_back(std::move(dropped));
            isOverflowed = false;
        } catch (...) {
            return NativeResult::error(native::errors::outOfMemory);
        }
    }
    return copied(target);
}

void EventQueue::cancel() noexcept {
    const std::scoped_lock lock(mutex);
    isCancelled = true;
    available.notify_all();
}

bool EventQueue::hasWork() const noexcept {
    return isCancelled || isOverflowed || !pending.empty();
}

jlong EventQueue::copied(std::span<std::byte> target) noexcept {
    std::size_t total = 0;
    while (!pending.empty() && total + pending.front().size() <= target.size()) {
        const auto& record = pending.front();
        std::memcpy(target.subspan(total).data(), record.data(), record.size());
        total += record.size();
        bytes -= record.size();
        pending.pop_front();
    }
    return NativeResult::of(total);
}

}
