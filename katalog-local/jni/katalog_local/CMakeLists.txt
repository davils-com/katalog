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

cmake_minimum_required(VERSION 3.20)
project(katalog_local LANGUAGES NONE)

if(NOT WIN32 AND NOT APPLE)
    return()
endif()

enable_language(CXX)
include("${CMAKE_CURRENT_LIST_DIR}/cmake/Hardening.cmake")

find_package(JNI REQUIRED)

file(GLOB KATALOG_NATIVE_SOURCES CONFIGURE_DEPENDS "src/native/*.cpp")
file(GLOB KATALOG_FILESYSTEM_LOCAL_SOURCES CONFIGURE_DEPENDS "src/*.cpp")

if(WIN32)
    file(GLOB KATALOG_NATIVE_PLATFORM_SOURCES CONFIGURE_DEPENDS "src/native/windows/*.cpp")
    file(GLOB KATALOG_FILESYSTEM_LOCAL_PLATFORM_SOURCES CONFIGURE_DEPENDS "src/windows/*.cpp")
endif()

if(APPLE)
    file(GLOB KATALOG_NATIVE_PLATFORM_SOURCES CONFIGURE_DEPENDS "src/native/darwin/*.cpp")
    file(GLOB KATALOG_FILESYSTEM_LOCAL_PLATFORM_SOURCES CONFIGURE_DEPENDS "src/darwin/*.cpp")
endif()

add_library(katalog_native STATIC ${KATALOG_NATIVE_SOURCES} ${KATALOG_NATIVE_PLATFORM_SOURCES})
target_include_directories(katalog_native PUBLIC include)
target_include_directories(katalog_native SYSTEM PUBLIC ${JNI_INCLUDE_DIRS})
katalog_harden(katalog_native)

add_library(katalog_local SHARED ${KATALOG_FILESYSTEM_LOCAL_SOURCES} ${KATALOG_FILESYSTEM_LOCAL_PLATFORM_SOURCES})
target_include_directories(katalog_local PRIVATE include ${KREATE_JNI_INCLUDE_DIRS})
target_link_libraries(katalog_local PRIVATE katalog_native)

if(WIN32)
    target_link_libraries(katalog_local PRIVATE ntdll advapi32)
endif()

if(APPLE)
    target_link_libraries(katalog_local PRIVATE "-framework CoreServices" "-framework CoreFoundation")
endif()

katalog_harden(katalog_local)
