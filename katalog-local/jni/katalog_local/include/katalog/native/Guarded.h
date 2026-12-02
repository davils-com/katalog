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

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <jni.h>

namespace katalog::native {

template <typename Call> [[nodiscard]] jlong guarded(const Call& call) noexcept {
    try {
        return call();
    } catch (...) {
        return NativeResult::error(errors::outOfMemory);
    }
}

}
