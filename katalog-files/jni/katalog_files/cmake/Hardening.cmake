#
# Copyright 2026 Davils
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

include_guard(GLOBAL)

function(katalog_harden target)
    set_target_properties(${target} PROPERTIES
        CXX_STANDARD 20
        CXX_STANDARD_REQUIRED ON
        CXX_EXTENSIONS OFF
        POSITION_INDEPENDENT_CODE ON
        CXX_VISIBILITY_PRESET hidden
        VISIBILITY_INLINES_HIDDEN ON
    )
    if(WIN32)
        katalog_harden_msvc(${target})
        return()
    endif()
    if(APPLE)
        katalog_harden_apple(${target})
        return()
    endif()
    katalog_harden_linux(${target})
endfunction()

function(katalog_harden_msvc target)
    if(NOT CMAKE_CXX_COMPILER_ID STREQUAL "MSVC")
        message(FATAL_ERROR "The native library of katalog is built with MSVC on Windows, so that control flow guard and Spectre mitigation apply.")
    endif()
    set_target_properties(${target} PROPERTIES MSVC_RUNTIME_LIBRARY "MultiThreaded")
    target_compile_options(${target} PRIVATE /W4 /WX /permissive- /sdl /guard:cf /Qspectre /utf-8 /EHsc)
    target_compile_definitions(${target} PRIVATE UNICODE _UNICODE WIN32_LEAN_AND_MEAN NOMINMAX _WIN32_WINNT=0x0A00)
    get_target_property(type ${target} TYPE)
    if(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE /DYNAMICBASE /HIGHENTROPYVA /NXCOMPAT /GUARD:CF)
    endif()
    if(CMAKE_CXX_COMPILER_ARCHITECTURE_ID STREQUAL "ARM64")
        target_compile_options(${target} PRIVATE /guard:signret)
    elseif(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE /CETCOMPAT)
    endif()
    katalog_clang_tidy(${target})
endfunction()

function(katalog_harden_apple target)
    if(NOT CMAKE_CXX_COMPILER_ID MATCHES "Clang")
        message(FATAL_ERROR "The native library of katalog is built with Clang on macOS.")
    endif()
    target_compile_options(${target} PRIVATE
        -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion -Wshadow -Wold-style-cast -Wcast-qual
        -Wformat=2 -Wimplicit-fallthrough -Werror
        -fstack-protector-strong -fno-strict-aliasing -fno-common
    )
    target_compile_definitions(${target} PRIVATE _FORTIFY_SOURCE=2 _LIBCPP_HARDENING_MODE=_LIBCPP_HARDENING_MODE_FAST)
    if(CMAKE_OSX_ARCHITECTURES MATCHES "arm64" OR CMAKE_SYSTEM_PROCESSOR MATCHES "arm64")
        target_compile_options(${target} PRIVATE -mbranch-protection=standard)
    endif()
    get_target_property(type ${target} TYPE)
    if(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE -Wl,-dead_strip)
    endif()
endfunction()

function(katalog_harden_linux target)
    if(NOT CMAKE_CXX_COMPILER_ID MATCHES "GNU|Clang")
        message(FATAL_ERROR "The native library of katalog is built with GCC or Clang on Linux.")
    endif()
    target_compile_options(${target} PRIVATE
        -Werror -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion -Wshadow -Wold-style-cast -Wcast-qual
        -Wformat=2 -Wimplicit-fallthrough
        -fstack-protector-strong -fPIC -fvisibility=hidden -fno-strict-aliasing -fno-common
        -U_FORTIFY_SOURCE
    )
    if(CMAKE_CXX_COMPILER_ID STREQUAL "GNU" AND CMAKE_CXX_COMPILER_VERSION VERSION_LESS 12)
        target_compile_options(${target} PRIVATE -D_FORTIFY_SOURCE=2)
    else()
        target_compile_options(${target} PRIVATE -D_FORTIFY_SOURCE=3)
    endif()
    target_compile_definitions(${target} PRIVATE _GLIBCXX_ASSERTIONS)
    if(CMAKE_SYSTEM_PROCESSOR MATCHES "^(x86_64|AMD64|amd64)$")
        target_compile_options(${target} PRIVATE -fcf-protection=full)
    elseif(CMAKE_SYSTEM_PROCESSOR MATCHES "^(aarch64|arm64|ARM64)$")
        target_compile_options(${target} PRIVATE -mbranch-protection=standard)
    endif()
    get_target_property(type ${target} TYPE)
    if(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE -Wl,-z,relro,-z,now,-z,noexecstack)
    endif()
    find_program(KATALOG_CLANG_TIDY clang-tidy)
    if(KATALOG_CLANG_TIDY)
        set_target_properties(${target} PROPERTIES CXX_CLANG_TIDY "${KATALOG_CLANG_TIDY}")
    endif()
endfunction()

function(katalog_clang_tidy target)
    set(katalog_llvm_architecture x64)
    if(CMAKE_HOST_SYSTEM_PROCESSOR MATCHES "^(ARM64|arm64|aarch64)$")
        set(katalog_llvm_architecture ARM64)
    endif()
    find_program(KATALOG_CLANG_TIDY clang-tidy
        HINTS "$ENV{VCINSTALLDIR}Tools/Llvm/${katalog_llvm_architecture}/bin"
        REQUIRED
    )
    set_target_properties(${target} PROPERTIES CXX_CLANG_TIDY "${KATALOG_CLANG_TIDY};--extra-arg=/EHsc")
endfunction()
