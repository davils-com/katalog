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

#include "katalog/native/DirectBuffer.h"
#include "katalog/native/HandleTable.h"
#include "katalog/native/windows/Handle.h"

#include <array>
#include <atomic>
#include <cstddef>
#include <jni.h>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include <windows.h>

namespace katalog::filesystem::local::windows {

class DirectoryWatch final {
public:
    DirectoryWatch(HANDLE watched, HANDLE signal, std::size_t bufferBytes);
    ~DirectoryWatch();
    DirectoryWatch(const DirectoryWatch&) = delete;
    DirectoryWatch& operator=(const DirectoryWatch&) = delete;
    DirectoryWatch(DirectoryWatch&&) = delete;
    DirectoryWatch& operator=(DirectoryWatch&&) = delete;

    [[nodiscard]] jlong read(const native::DirectBuffer& target, jint length, jint timeoutMillis) noexcept;
    [[nodiscard]] jlong cancel() noexcept;

    [[nodiscard]] static jlong open(const std::wstring& path, jint bufferBytes) noexcept;
    [[nodiscard]] static native::HandleTable<DirectoryWatch>& table() noexcept;

private:
    [[nodiscard]] DWORD arm() noexcept;
    [[nodiscard]] jlong completed(const native::DirectBuffer& target, jint length) noexcept;

    native::windows::Handle directory;
    native::windows::Handle event;
    std::size_t bytesPerBuffer;
    std::array<std::vector<DWORD>, 2> buffers;
    OVERLAPPED overlapped{};
    std::size_t active = 0;
    bool armed = false;
    std::atomic<bool> cancelled{false};
    std::mutex reading;
};

}
