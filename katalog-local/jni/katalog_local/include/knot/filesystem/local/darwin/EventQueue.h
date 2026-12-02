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

#include <condition_variable>
#include <cstddef>
#include <cstdint>
#include <deque>
#include <jni.h>
#include <mutex>
#include <span>
#include <string_view>
#include <vector>

namespace katalog::filesystem::local::darwin {

class EventQueue final {
public:
    explicit EventQueue(std::size_t limit) noexcept;

    void push(std::uint32_t flags, std::uint64_t eventId, std::string_view path) noexcept;
    [[nodiscard]] jlong drain(std::span<std::byte> target, jint timeoutMillis) noexcept;
    void cancel() noexcept;

    [[nodiscard]] static std::vector<std::byte> encode(std::uint32_t flags, std::uint64_t eventId,
                                                       std::string_view path);

private:
    [[nodiscard]] bool hasWork() const noexcept;
    [[nodiscard]] jlong copied(std::span<std::byte> target) noexcept;

    std::size_t capacity;
    std::size_t bytes = 0;
    bool isOverflowed = false;
    bool isCancelled = false;
    std::deque<std::vector<std::byte>> pending;
    std::mutex mutex;
    std::condition_variable available;
};

}
