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

#include "katalog/native/NativeResult.h"

namespace katalog::native {

namespace {

constexpr std::uint64_t positiveMask = 0x7FFF'FFFF'FFFF'FFFFULL;

}

jlong NativeResult::of(std::uint64_t value) noexcept {
    return static_cast<jlong>(value & positiveMask);
}

jlong NativeResult::error(std::uint32_t code) noexcept {
    if (code == 0U) {
        return -1;
    }
    return -static_cast<jlong>(code);
}

}
