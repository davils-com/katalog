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

#include "katalog/native/HandleTable.h"
#include "katalog/native/windows/Handle.h"

#include <jni.h>
#include <memory>
#include <windows.h>

namespace katalog::filesystem::local::windows {

class FileObject final {
public:
    explicit FileObject(HANDLE owned) noexcept;

    [[nodiscard]] HANDLE get() const noexcept;

    [[nodiscard]] static native::HandleTable<FileObject>& table() noexcept;
    [[nodiscard]] static jlong registered(HANDLE value) noexcept;

private:
    native::windows::Handle handle;
};

}
