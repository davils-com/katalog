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

#include "katalog/filesystem/local/windows/FileObject.h"

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

namespace katalog::filesystem::local::windows {

using native::HandleTable;
using native::NativeResult;

FileObject::FileObject(HANDLE owned) noexcept : handle(owned) {}

HANDLE FileObject::get() const noexcept {
    return handle.get();
}

HandleTable<FileObject>& FileObject::table() noexcept {
    static HandleTable<FileObject> files;
    return files;
}

jlong FileObject::registered(HANDLE value) noexcept {
    try {
        auto file = std::make_shared<FileObject>(value);
        const auto id = table().insert(std::move(file));
        if (!id.has_value()) {
            return NativeResult::error(native::errors::tooManyHandles);
        }
        return *id;
    } catch (...) {
        CloseHandle(value);
        return NativeResult::error(native::errors::outOfMemory);
    }
}

}
