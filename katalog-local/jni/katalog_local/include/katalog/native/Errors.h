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

#include <cstdint>

#ifdef _WIN32
#include <windows.h>
#else
#include <cerrno>
#endif

namespace katalog::native::errors {

#ifdef _WIN32
inline constexpr std::uint32_t outOfMemory = ERROR_NOT_ENOUGH_MEMORY;
inline constexpr std::uint32_t invalidArgument = ERROR_INVALID_PARAMETER;
inline constexpr std::uint32_t badHandle = ERROR_INVALID_HANDLE;
inline constexpr std::uint32_t notSupported = ERROR_NOT_SUPPORTED;
inline constexpr std::uint32_t cancelled = ERROR_OPERATION_ABORTED;
inline constexpr std::uint32_t tooManyHandles = ERROR_TOO_MANY_OPEN_FILES;
#else
inline constexpr std::uint32_t outOfMemory = ENOMEM;
inline constexpr std::uint32_t invalidArgument = EINVAL;
inline constexpr std::uint32_t badHandle = EBADF;
inline constexpr std::uint32_t notSupported = ENOTSUP;
inline constexpr std::uint32_t cancelled = ECANCELED;
inline constexpr std::uint32_t tooManyHandles = EMFILE;
#endif

}
