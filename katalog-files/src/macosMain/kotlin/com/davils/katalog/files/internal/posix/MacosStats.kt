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
import platform.posix.UTIME_OMIT
import platform.posix.stat
import platform.posix.timespec
import kotlin.time.Instant

private const val PERMISSION_BITS: Int = 0x1FF

internal object MacosStats {
    private val types: Map<Int, FileType> = mapOf(
        S_IFREG to FileType.RegularFile,
        S_IFDIR to FileType.Directory,
        S_IFLNK to FileType.SymbolicLink,
    )

    fun of(info: stat): PosixStat {
        val mode = info.st_mode.toInt()
        return PosixStat(
            type = types[mode and S_IFMT] ?: FileType.Other,
            mode = mode and PERMISSION_BITS,
            size = info.st_size,
            lastModified = Instant.fromEpochSeconds(info.st_mtimespec.tv_sec, info.st_mtimespec.tv_nsec),
            lastAccess = Instant.fromEpochSeconds(info.st_atimespec.tv_sec, info.st_atimespec.tv_nsec),
            creation = Instant.fromEpochSeconds(info.st_birthtimespec.tv_sec, info.st_birthtimespec.tv_nsec),
            device = info.st_dev.toLong(),
            inode = info.st_ino.toLong(),
            user = info.st_uid.toInt(),
            group = info.st_gid.toInt(),
            linkCount = info.st_nlink.toLong(),
        )
    }

    fun fill(target: timespec, time: Instant?) {
        target.tv_sec = time?.epochSeconds ?: 0
        target.tv_nsec = time?.nanosecondsOfSecond?.toLong() ?: UTIME_OMIT.toLong()
    }
}
