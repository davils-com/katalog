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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileType
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.S_IFDIR
import platform.posix.S_IFLNK
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.timespec
import kotlin.time.Instant

private const val PERMISSION_BITS: Int = 0x1FF

private val types: Map<Int, FileType> = mapOf(
    S_IFREG to FileType.RegularFile,
    S_IFDIR to FileType.Directory,
    S_IFLNK to FileType.SymbolicLink,
)

internal fun fileTypeOf(mode: Int): FileType = types[mode and S_IFMT] ?: FileType.Other

internal fun permissionsOf(mode: Int): Int = mode and PERMISSION_BITS

internal fun fillTime(target: timespec, time: Instant?) {
    target.tv_sec = time?.epochSeconds ?: 0
    target.tv_nsec = time?.nanosecondsOfSecond?.toLong() ?: omittedTime()
}
