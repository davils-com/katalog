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

#include "katalog/local/windows/FileCalls.h"

#include "katalog/local/windows/FileObject.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog/native/windows/Handle.h"
#include "katalog/native/windows/LocalMemory.h"
#include "katalog/native/windows/Win32Result.h"

#include <aclapi.h>
#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <sddl.h>
#include <span>
#include <vector>
#include <winioctl.h>
#include <winternl.h>

extern "C" NTSTATUS NTAPI NtQueryInformationFile(HANDLE fileHandle, PIO_STATUS_BLOCK ioStatusBlock,
                                                 PVOID fileInformation, ULONG length,
                                                 FILE_INFORMATION_CLASS fileInformationClass);

extern "C" NTSTATUS NTAPI NtSetInformationFile(HANDLE fileHandle, PIO_STATUS_BLOCK ioStatusBlock,
                                               PVOID fileInformation, ULONG length,
                                               FILE_INFORMATION_CLASS fileInformationClass);

namespace katalog::local::windows {

using native::DirectBuffer;
using native::NativeResult;
using native::windows::Handle;
using native::windows::LocalMemory;
using native::windows::Win32Result;

namespace {

constexpr DWORD shareAll = FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE;
constexpr DWORD rootAccess = FILE_LIST_DIRECTORY | FILE_TRAVERSE | FILE_READ_ATTRIBUTES | SYNCHRONIZE;
constexpr int fileStatInformation = 68;
constexpr int fileRenameInformationEx = 65;
constexpr auto fileDispositionInfoEx = static_cast<FILE_INFO_BY_HANDLE_CLASS>(21);
constexpr DWORD renameReplaceIfExists = 0x1;
constexpr DWORD renamePosixSemantics = 0x2;
constexpr DWORD dispositionDelete = 0x1;
constexpr DWORD dispositionPosixSemantics = 0x2;
constexpr ULONG statInformationSize = 72;
constexpr DWORD identitySize = sizeof(FILE_ID_INFO);
constexpr DWORD settableAttributes = FILE_ATTRIBUTE_READONLY | FILE_ATTRIBUTE_HIDDEN | FILE_ATTRIBUTE_SYSTEM |
                                     FILE_ATTRIBUTE_ARCHIVE | FILE_ATTRIBUTE_TEMPORARY |
                                     FILE_ATTRIBUTE_NOT_CONTENT_INDEXED;
constexpr unsigned highShift = 32U;
// Both halves of the offset at MAXDWORD make WriteFile append at the end of the file in one call.
constexpr jlong atTheEnd = -1;
constexpr std::size_t maxNameCharacters = 32'767;

struct FileDispositionInfoEx final {
    DWORD flags;
};

[[nodiscard]] HANDLE handleOf(jlong handle, std::shared_ptr<FileObject>& holder) noexcept {
    holder = FileObject::table().find(handle);
    if (holder == nullptr) {
        return nullptr;
    }
    return holder->get();
}

[[nodiscard]] OVERLAPPED overlappedAt(jlong position) noexcept {
    OVERLAPPED overlapped{};
    const auto offset = static_cast<std::uint64_t>(position);
    const std::array<DWORD, 2> parts{static_cast<DWORD>(offset & MAXDWORD), static_cast<DWORD>(offset >> highShift)};
    const auto target = std::as_writable_bytes(std::span(&overlapped, 1)).subspan(offsetof(OVERLAPPED, Offset));
    std::memcpy(target.data(), parts.data(), sizeof(parts));
    return overlapped;
}

[[nodiscard]] UNICODE_STRING unicodeOf(std::wstring& text) noexcept {
    UNICODE_STRING value{};
    const auto bytes = static_cast<USHORT>(text.size() * sizeof(wchar_t));
    value.Length = bytes;
    value.MaximumLength = bytes;
    value.Buffer = text.empty() ? nullptr : text.data();
    return value;
}

}

jlong FileCalls::openRoot(const std::wstring& path) noexcept {
    auto* const opened =
        CreateFileW(path.c_str(), rootAccess, shareAll, nullptr, OPEN_EXISTING, FILE_FLAG_BACKUP_SEMANTICS, nullptr);
    if (opened == INVALID_HANDLE_VALUE) {
        return Win32Result::lastError();
    }
    return FileObject::registered(opened);
}

jlong FileCalls::openBeneath(jlong parent, std::wstring name, const OpenRequest& request,
                             const std::wstring& descriptor) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const root = handleOf(parent, holder);
    if (root == nullptr || name.size() > maxNameCharacters) {
        return NativeResult::error(root == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    LocalMemory security;
    const bool hasDescriptor = !descriptor.empty();
    if (hasDescriptor && ConvertStringSecurityDescriptorToSecurityDescriptorW(descriptor.c_str(), SDDL_REVISION_1,
                                                                              security.receive(), nullptr) == FALSE) {
        return Win32Result::lastError();
    }
    UNICODE_STRING objectName = unicodeOf(name);
    OBJECT_ATTRIBUTES attributes{};
    attributes.Length = sizeof(OBJECT_ATTRIBUTES);
    attributes.RootDirectory = root;
    attributes.ObjectName = &objectName;
    attributes.Attributes = static_cast<ULONG>(request.objectAttributes);
    attributes.SecurityDescriptor = security.get();
    IO_STATUS_BLOCK status{};
    HANDLE opened = nullptr;
    const NTSTATUS created = NtCreateFile(
        &opened, static_cast<ACCESS_MASK>(request.access), &attributes, &status, nullptr, FILE_ATTRIBUTE_NORMAL,
        shareAll, static_cast<ULONG>(request.disposition), static_cast<ULONG>(request.options), nullptr, 0);
    if (created < 0) {
        return Win32Result::ofStatus(created);
    }
    return FileObject::registered(opened);
}

jlong FileCalls::close(jlong handle) noexcept {
    const std::shared_ptr<FileObject> removed = FileObject::table().remove(handle);
    if (removed == nullptr) {
        return NativeResult::error(ERROR_INVALID_HANDLE);
    }
    return NativeResult::of(0U);
}

jlong FileCalls::read(jlong handle, jlong position, const DirectBuffer& target, jint length) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr || position < 0 || !target.fits(length)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    OVERLAPPED overlapped = overlappedAt(position);
    DWORD transferred = 0;
    const auto bytes = target.bytes(length);
    if (ReadFile(file, bytes.data(), static_cast<DWORD>(length), &transferred, &overlapped) == FALSE) {
        const DWORD failure = GetLastError();
        return failure == ERROR_HANDLE_EOF ? NativeResult::of(0U) : NativeResult::error(failure);
    }
    return NativeResult::of(transferred);
}

jlong FileCalls::write(jlong handle, jlong position, const DirectBuffer& source, jint length) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr || position < atTheEnd || !source.fits(length)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    OVERLAPPED overlapped = overlappedAt(position);
    DWORD transferred = 0;
    const auto bytes = source.bytes(length);
    if (WriteFile(file, bytes.data(), static_cast<DWORD>(length), &transferred, &overlapped) == FALSE) {
        return Win32Result::lastError();
    }
    return NativeResult::of(transferred);
}

jlong FileCalls::flush(jlong handle) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr) {
        return NativeResult::error(ERROR_INVALID_HANDLE);
    }
    return Win32Result::ofSuccess(FlushFileBuffers(file));
}

jlong FileCalls::stat(jlong handle, const DirectBuffer& target) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr || !target.fits(statInformationSize)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    IO_STATUS_BLOCK status{};
    const auto informationClass = static_cast<FILE_INFORMATION_CLASS>(fileStatInformation);
    const auto bytes = target.bytes(statInformationSize);
    return Win32Result::ofStatus(
        NtQueryInformationFile(file, &status, bytes.data(), statInformationSize, informationClass));
}

jlong FileCalls::identify(jlong handle, const DirectBuffer& target) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr || !target.fits(identitySize)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    const auto bytes = target.bytes(identitySize);
    return Win32Result::ofSuccess(GetFileInformationByHandleEx(file, FileIdInfo, bytes.data(), identitySize));
}

jlong FileCalls::readDirectory(jlong handle, const DirectBuffer& target, jint length, bool restart) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const directory = handleOf(handle, holder);
    if (directory == nullptr || length <= 0 || !target.fits(length)) {
        return NativeResult::error(directory == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    const FILE_INFO_BY_HANDLE_CLASS kind = restart ? FileFullDirectoryRestartInfo : FileFullDirectoryInfo;
    const auto bytes = target.bytes(length);
    if (GetFileInformationByHandleEx(directory, kind, bytes.data(), static_cast<DWORD>(length)) == FALSE) {
        return Win32Result::lastError();
    }
    return NativeResult::of(static_cast<std::uint64_t>(length));
}

jlong FileCalls::rename(jlong handle, jlong targetParent, const std::wstring& name, bool replaces) noexcept {
    return native::guarded([&]() -> jlong { return renamed(handle, targetParent, name, replaces); });
}

jlong FileCalls::renamed(jlong handle, jlong targetParent, const std::wstring& name, bool replaces) {
    std::shared_ptr<FileObject> holder;
    std::shared_ptr<FileObject> targetHolder;
    auto* const file = handleOf(handle, holder);
    const auto* const target = handleOf(targetParent, targetHolder);
    if (file == nullptr || target == nullptr || name.empty() || name.size() > maxNameCharacters) {
        return NativeResult::error(file == nullptr || target == nullptr ? ERROR_INVALID_HANDLE
                                                                        : ERROR_INVALID_PARAMETER);
    }
    const std::size_t nameBytes = name.size() * sizeof(wchar_t);
    const std::size_t size = offsetof(FILE_RENAME_INFO, FileName) + nameBytes + sizeof(wchar_t);
    std::vector<std::uint64_t> storage((size + sizeof(std::uint64_t) - 1U) / sizeof(std::uint64_t), 0U);
    const auto bytes = std::as_writable_bytes(std::span(storage));
    const DWORD flags = renamePosixSemantics | (replaces ? renameReplaceIfExists : 0U);
    const auto nameLength = static_cast<DWORD>(nameBytes);
    std::memcpy(bytes.data(), &flags, sizeof(flags));
    const auto* const root = static_cast<const void*>(&target);
    std::memcpy(bytes.subspan(offsetof(FILE_RENAME_INFO, RootDirectory)).data(), root, sizeof(target));
    std::memcpy(bytes.subspan(offsetof(FILE_RENAME_INFO, FileNameLength)).data(), &nameLength, sizeof(nameLength));
    std::memcpy(bytes.subspan(offsetof(FILE_RENAME_INFO, FileName)).data(), name.data(), nameBytes);
    IO_STATUS_BLOCK status{};
    const auto informationClass = static_cast<FILE_INFORMATION_CLASS>(fileRenameInformationEx);
    return Win32Result::ofStatus(
        NtSetInformationFile(file, &status, storage.data(), static_cast<ULONG>(size), informationClass));
}

jlong FileCalls::dispose(jlong handle) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr) {
        return NativeResult::error(ERROR_INVALID_HANDLE);
    }
    FileDispositionInfoEx disposition{dispositionDelete | dispositionPosixSemantics};
    return Win32Result::ofSuccess(
        SetFileInformationByHandle(file, fileDispositionInfoEx, &disposition, sizeof(disposition)));
}

jlong FileCalls::finalPath(jlong handle, const DirectBuffer& target, jint characters) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    const jlong bytes = static_cast<jlong>(characters) * static_cast<jlong>(sizeof(wchar_t));
    if (file == nullptr || characters <= 0 || !target.fits(bytes)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    auto* const text = reinterpret_cast<wchar_t*>(target.bytes(bytes).data());
    const DWORD written =
        GetFinalPathNameByHandleW(file, text, static_cast<DWORD>(characters), FILE_NAME_NORMALIZED | VOLUME_NAME_DOS);
    if (written == 0U) {
        return Win32Result::lastError();
    }
    return NativeResult::of(written);
}

jlong FileCalls::readReparse(jlong handle, const DirectBuffer& target, jint length) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr || length <= 0 || !target.fits(length)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    DWORD returned = 0;
    const auto bytes = target.bytes(length);
    if (DeviceIoControl(file, FSCTL_GET_REPARSE_POINT, nullptr, 0, bytes.data(), static_cast<DWORD>(length), &returned,
                        nullptr) == FALSE) {
        return Win32Result::lastError();
    }
    return NativeResult::of(returned);
}

jlong FileCalls::writeReparse(jlong handle, const DirectBuffer& source, jint length) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr || length <= 0 || !source.fits(length)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    DWORD returned = 0;
    const auto bytes = source.bytes(length);
    return Win32Result::ofSuccess(DeviceIoControl(file, FSCTL_SET_REPARSE_POINT, bytes.data(),
                                                  static_cast<DWORD>(length), nullptr, 0, &returned, nullptr));
}

jlong FileCalls::lock(jlong handle, bool exclusive) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr) {
        return NativeResult::error(ERROR_INVALID_HANDLE);
    }
    OVERLAPPED overlapped{};
    const DWORD flags = LOCKFILE_FAIL_IMMEDIATELY | (exclusive ? LOCKFILE_EXCLUSIVE_LOCK : 0U);
    return Win32Result::ofSuccess(LockFileEx(file, flags, 0, MAXDWORD, MAXDWORD, &overlapped));
}

jlong FileCalls::unlock(jlong handle) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr) {
        return NativeResult::error(ERROR_INVALID_HANDLE);
    }
    OVERLAPPED overlapped{};
    return Win32Result::ofSuccess(UnlockFileEx(file, 0, MAXDWORD, MAXDWORD, &overlapped));
}

jlong FileCalls::setAttributes(jlong handle, jint attributes) noexcept {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    if (file == nullptr) {
        return NativeResult::error(ERROR_INVALID_HANDLE);
    }
    FILE_BASIC_INFO basic{};
    const DWORD settable = static_cast<DWORD>(attributes) & settableAttributes;
    basic.FileAttributes = settable == 0U ? FILE_ATTRIBUTE_NORMAL : settable;
    return Win32Result::ofSuccess(SetFileInformationByHandle(file, FileBasicInfo, &basic, sizeof(basic)));
}

jlong FileCalls::currentUserSid(const DirectBuffer& target, jint characters) noexcept {
    return native::guarded([&]() -> jlong { return userSid(target, characters); });
}

jlong FileCalls::userSid(const DirectBuffer& target, jint characters) {
    const jlong bytes = static_cast<jlong>(characters) * static_cast<jlong>(sizeof(wchar_t));
    if (characters <= 0 || !target.fits(bytes)) {
        return NativeResult::error(ERROR_INVALID_PARAMETER);
    }
    HANDLE token = nullptr;
    if (OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY, &token) == FALSE) {
        return Win32Result::lastError();
    }
    const Handle owned(token);
    DWORD needed = 0;
    GetTokenInformation(owned.get(), TokenUser, nullptr, 0, &needed);
    if (needed == 0U) {
        return Win32Result::lastError();
    }
    std::vector<std::uint64_t> storage((needed + sizeof(std::uint64_t) - 1U) / sizeof(std::uint64_t), 0U);
    if (GetTokenInformation(owned.get(), TokenUser, storage.data(), needed, &needed) == FALSE) {
        return Win32Result::lastError();
    }
    const auto* const user = reinterpret_cast<const TOKEN_USER*>(storage.data());
    return sidText(user->User.Sid, target, characters);
}

jlong FileCalls::ownerSid(jlong handle, const DirectBuffer& target, jint characters) noexcept {
    return native::guarded([&]() -> jlong { return owner(handle, target, characters); });
}

jlong FileCalls::owner(jlong handle, const DirectBuffer& target, jint characters) {
    std::shared_ptr<FileObject> holder;
    auto* const file = handleOf(handle, holder);
    const jlong bytes = static_cast<jlong>(characters) * static_cast<jlong>(sizeof(wchar_t));
    if (file == nullptr || characters <= 0 || !target.fits(bytes)) {
        return NativeResult::error(file == nullptr ? ERROR_INVALID_HANDLE : ERROR_INVALID_PARAMETER);
    }
    PSID sid = nullptr;
    LocalMemory descriptor;
    const DWORD queried = GetSecurityInfo(file, SE_FILE_OBJECT, OWNER_SECURITY_INFORMATION, &sid, nullptr, nullptr,
                                          nullptr, descriptor.receive());
    if (queried != ERROR_SUCCESS) {
        return NativeResult::error(queried);
    }
    return sidText(sid, target, characters);
}

jlong FileCalls::sidText(PSID sid, const DirectBuffer& target, jint characters) {
    const jlong bytes = static_cast<jlong>(characters) * static_cast<jlong>(sizeof(wchar_t));
    LocalMemory text;
    if (ConvertSidToStringSidW(sid, reinterpret_cast<LPWSTR*>(text.receive())) == FALSE) {
        return Win32Result::lastError();
    }
    const std::wstring converted(static_cast<const wchar_t*>(text.get()));
    if (converted.size() >= static_cast<std::size_t>(characters)) {
        return NativeResult::error(ERROR_INSUFFICIENT_BUFFER);
    }
    std::memcpy(target.bytes(bytes).data(), converted.data(), converted.size() * sizeof(wchar_t));
    return NativeResult::of(converted.size());
}

}
