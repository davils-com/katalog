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

package com.davils.katalog.files.internal.posix

internal object LinuxCalls {
    const val OPENAT: Long = 257
    const val MKDIRAT: Long = 258
    const val FCHOWNAT: Long = 260
    const val NEWFSTATAT: Long = 262
    const val UNLINKAT: Long = 263
    const val RENAMEAT: Long = 264
    const val LINKAT: Long = 265
    const val SYMLINKAT: Long = 266
    const val READLINKAT: Long = 267
    const val FACCESSAT: Long = 269
    const val UTIMENSAT: Long = 280
    const val RENAMEAT2: Long = 316
    const val FCHMODAT2: Long = 452

    const val AT_FDCWD: Long = -100
    const val AT_SYMLINK_NOFOLLOW: Long = 0x100
    const val AT_REMOVEDIR: Long = 0x200
    const val RENAME_NOREPLACE: Long = 1
    const val O_PATH: Int = 0x200000
    const val UTIME_OMIT: Long = (1L shl 30) - 2
    const val F_OFD_SETLK: Int = 37
    const val NONE: Long = 0
}
