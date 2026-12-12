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

#include "katalog/native/windows/WideText.h"

#include <cstring>

namespace katalog::native::windows {

namespace {

constexpr jint maxCharacters = 32'767;

}

static_assert(sizeof(wchar_t) == sizeof(char16_t));

WideText::WideText(const DirectBuffer& buffer, jint characters) {
    if (characters < 0 || characters > maxCharacters) {
        return;
    }
    const auto bytes = buffer.bytes(static_cast<jlong>(characters) * static_cast<jlong>(sizeof(wchar_t)));
    if (bytes.data() == nullptr && characters > 0) {
        return;
    }
    text.resize(static_cast<std::size_t>(characters));
    if (!bytes.empty()) {
        std::memcpy(text.data(), bytes.data(), bytes.size());
    }
    valid = text.find(L'\0') == std::wstring::npos;
}

bool WideText::isValid() const noexcept {
    return valid;
}

const std::wstring& WideText::get() const noexcept {
    return text;
}

}
