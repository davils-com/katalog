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

#include "katalog/filesystem/local/windows/DirectoryWatch.h"

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/windows/Win32Result.h"

#include <cstring>
#include <utility>

namespace katalog::filesystem::local::windows {

using native::DirectBuffer;
using native::HandleTable;
using native::NativeResult;
using native::windows::Win32Result;

namespace {

constexpr DWORD changeFilter = FILE_NOTIFY_CHANGE_FILE_NAME | FILE_NOTIFY_CHANGE_DIR_NAME |
                               FILE_NOTIFY_CHANGE_ATTRIBUTES | FILE_NOTIFY_CHANGE_SIZE | FILE_NOTIFY_CHANGE_LAST_WRITE |
                               FILE_NOTIFY_CHANGE_CREATION | FILE_NOTIFY_CHANGE_SECURITY;
constexpr DWORD shareAll = FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE;
constexpr jint minimumBufferBytes = 64 * 1'024;
constexpr jint maximumBufferBytes = 1'024 * 1'024;

}

DirectoryWatch::DirectoryWatch(HANDLE watched, HANDLE signal, std::size_t bufferBytes)
    : directory(watched), event(signal), bytesPerBuffer(bufferBytes),
      buffers{std::vector<DWORD>(bufferBytes / sizeof(DWORD)), std::vector<DWORD>(bufferBytes / sizeof(DWORD))} {}

DirectoryWatch::~DirectoryWatch() {
    if (!armed) {
        return;
    }
    CancelIoEx(directory.get(), &overlapped);
    DWORD transferred = 0;
    GetOverlappedResult(directory.get(), &overlapped, &transferred, TRUE);
}

jlong DirectoryWatch::open(const std::wstring& path, jint bufferBytes) noexcept {
    if (bufferBytes < minimumBufferBytes || bufferBytes > maximumBufferBytes) {
        return NativeResult::error(ERROR_INVALID_PARAMETER);
    }
    auto* const opened = CreateFileW(path.c_str(), FILE_LIST_DIRECTORY, shareAll, nullptr, OPEN_EXISTING,
                                     FILE_FLAG_BACKUP_SEMANTICS | FILE_FLAG_OVERLAPPED, nullptr);
    if (opened == INVALID_HANDLE_VALUE) {
        return Win32Result::lastError();
    }
    auto* const signal = CreateEventW(nullptr, TRUE, FALSE, nullptr);
    if (signal == nullptr) {
        const jlong failure = Win32Result::lastError();
        CloseHandle(opened);
        return failure;
    }
    try {
        auto watch = std::make_shared<DirectoryWatch>(opened, signal, static_cast<std::size_t>(bufferBytes));
        const DWORD armedFailure = watch->arm();
        if (armedFailure != ERROR_SUCCESS) {
            return NativeResult::error(armedFailure);
        }
        const auto id = table().insert(std::move(watch));
        if (!id.has_value()) {
            return NativeResult::error(native::errors::tooManyHandles);
        }
        return *id;
    } catch (...) {
        CloseHandle(signal);
        CloseHandle(opened);
        return NativeResult::error(native::errors::outOfMemory);
    }
}

HandleTable<DirectoryWatch>& DirectoryWatch::table() noexcept {
    static HandleTable<DirectoryWatch> watches;
    return watches;
}

jlong DirectoryWatch::read(const DirectBuffer& target, jint length, jint timeoutMillis) noexcept {
    const std::scoped_lock lock(reading);
    const bool isUsable = target.fits(length) && std::cmp_greater_equal(length, bytesPerBuffer) && timeoutMillis >= 0;
    if (cancelled.load() || !isUsable) {
        return NativeResult::error(cancelled.load() ? ERROR_OPERATION_ABORTED : ERROR_INVALID_PARAMETER);
    }
    const DWORD armedFailure = armed ? ERROR_SUCCESS : arm();
    if (armedFailure != ERROR_SUCCESS) {
        return NativeResult::error(armedFailure);
    }
    const DWORD waited = WaitForSingleObject(event.get(), static_cast<DWORD>(timeoutMillis));
    if (waited == WAIT_TIMEOUT) {
        return NativeResult::of(0U);
    }
    if (waited != WAIT_OBJECT_0) {
        return Win32Result::lastError();
    }
    return completed(target, length);
}

jlong DirectoryWatch::completed(const DirectBuffer& target, jint length) noexcept {
    DWORD transferred = 0;
    const BOOL succeeded = GetOverlappedResult(directory.get(), &overlapped, &transferred, FALSE);
    const DWORD failure = succeeded == FALSE ? GetLastError() : ERROR_SUCCESS;
    armed = false;
    const std::size_t finished = active;
    active ^= 1U;
    if (cancelled.load() || failure == ERROR_OPERATION_ABORTED) {
        return NativeResult::error(ERROR_OPERATION_ABORTED);
    }
    static_cast<void>(arm());
    if (failure != ERROR_SUCCESS) {
        return NativeResult::error(failure);
    }
    if (transferred == 0U || transferred > bytesPerBuffer) {
        return NativeResult::error(ERROR_NOTIFY_ENUM_DIR);
    }
    std::memcpy(target.bytes(length).data(), buffers.at(finished).data(), transferred);
    return NativeResult::of(transferred);
}

jlong DirectoryWatch::cancel() noexcept {
    cancelled.store(true);
    if (CancelIoEx(directory.get(), nullptr) == FALSE && GetLastError() != ERROR_NOT_FOUND) {
        return Win32Result::lastError();
    }
    return NativeResult::of(0U);
}

DWORD DirectoryWatch::arm() noexcept {
    overlapped = OVERLAPPED{};
    overlapped.hEvent = event.get();
    auto& buffer = buffers.at(active);
    const BOOL started = ReadDirectoryChangesW(directory.get(), buffer.data(), static_cast<DWORD>(bytesPerBuffer), TRUE,
                                               changeFilter, nullptr, &overlapped, nullptr);
    if (started == FALSE) {
        return GetLastError();
    }
    armed = true;
    return ERROR_SUCCESS;
}

}
