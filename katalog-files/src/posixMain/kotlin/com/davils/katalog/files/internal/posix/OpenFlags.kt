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

import com.davils.katalog.files.internal.disk.OpenRequest
import platform.posix.O_APPEND
import platform.posix.O_CLOEXEC
import platform.posix.O_CREAT
import platform.posix.O_DIRECTORY
import platform.posix.O_DSYNC
import platform.posix.O_EXCL
import platform.posix.O_NOFOLLOW
import platform.posix.O_RDONLY
import platform.posix.O_RDWR
import platform.posix.O_SYNC
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY

internal val DIRECTORY_FLAGS: Int = O_RDONLY or O_DIRECTORY or O_CLOEXEC

internal fun nofollow(isFollowingLinks: Boolean): Int = O_NOFOLLOW.takeUnless { isFollowingLinks } ?: 0

internal fun flagsOf(request: OpenRequest): Int {
    val isReadWrite = request.isReading && request.isWriting
    val access = O_RDWR.takeIf { isReadWrite } ?: O_WRONLY.takeIf { request.isWriting } ?: O_RDONLY
    val options = listOf(
        O_APPEND to request.isAppending,
        O_CREAT to request.isCreating,
        O_EXCL to request.isExclusive,
        O_TRUNC to request.isTruncating,
        O_SYNC to request.isSyncing,
        O_DSYNC to request.isDataSyncing,
        O_NOFOLLOW to !request.isFollowingLinks,
    )
    return options.fold(access or O_CLOEXEC) { flags, [flag, isSet] -> flags or (flag.takeIf { isSet } ?: 0) }
}
