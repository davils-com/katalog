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

#include <jni.h>
#include <string>
#include <windows.h>

namespace katalog::files::windows {

struct OpenRequest final {
    jint access;
    jint disposition;
    jint options;
    jint objectAttributes;
};

struct BasicTimes final {
    jlong creation;
    jlong lastAccess;
    jlong lastWrite;
};

class FileCalls final {
public:
    [[nodiscard]] static jlong openRoot(const std::wstring& path, bool isSearching) noexcept;
    [[nodiscard]] static jlong openBeneath(jlong parent, std::wstring name, const OpenRequest& request,
                                           const std::wstring& descriptor) noexcept;
    [[nodiscard]] static jlong close(jlong handle) noexcept;
    [[nodiscard]] static jlong finalPath(jlong handle, const native::DirectBuffer& target, jint characters) noexcept;
    [[nodiscard]] static jlong currentUserSid(const native::DirectBuffer& target, jint characters) noexcept;
    [[nodiscard]] static jlong read(jlong handle, jlong position, const native::DirectBuffer& target,
                                    jint length) noexcept;
    [[nodiscard]] static jlong write(jlong handle, jlong position, const native::DirectBuffer& source,
                                     jint length) noexcept;
    [[nodiscard]] static jlong flush(jlong handle) noexcept;
    [[nodiscard]] static jlong truncate(jlong handle, jlong size) noexcept;
    [[nodiscard]] static jlong lock(jlong handle, jlong position, jlong size, bool exclusive) noexcept;
    [[nodiscard]] static jlong unlock(jlong handle, jlong position, jlong size) noexcept;
    [[nodiscard]] static jlong stat(jlong handle, const native::DirectBuffer& target, jint length) noexcept;
    [[nodiscard]] static jlong identify(jlong handle, const native::DirectBuffer& target, jint length) noexcept;
    [[nodiscard]] static jlong readDirectory(jlong handle, const native::DirectBuffer& target, jint length,
                                             bool restart) noexcept;
    [[nodiscard]] static jlong rename(jlong handle, jlong targetParent, const std::wstring& name,
                                      bool replaces) noexcept;
    [[nodiscard]] static jlong link(jlong handle, jlong targetParent, const std::wstring& name) noexcept;
    [[nodiscard]] static jlong dispose(jlong handle) noexcept;
    [[nodiscard]] static jlong readReparse(jlong handle, const native::DirectBuffer& target, jint length) noexcept;
    [[nodiscard]] static jlong writeReparse(jlong handle, const native::DirectBuffer& source, jint length) noexcept;
    [[nodiscard]] static jlong setBasic(jlong handle, const BasicTimes& times, jint attributes) noexcept;
    [[nodiscard]] static jlong ownerSid(jlong handle, const native::DirectBuffer& target, jint characters) noexcept;

private:
    [[nodiscard]] static jlong named(jlong handle, jlong targetParent, const std::wstring& name, DWORD flags,
                                     int informationClass);
    [[nodiscard]] static jlong userSid(const native::DirectBuffer& target, jint characters);
    [[nodiscard]] static jlong owner(jlong handle, const native::DirectBuffer& target, jint characters);
    [[nodiscard]] static jlong sidText(PSID sid, const native::DirectBuffer& target, jint characters);
};

}
