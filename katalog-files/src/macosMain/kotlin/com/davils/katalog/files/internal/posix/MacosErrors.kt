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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import platform.posix.EACCES
import platform.posix.EAGAIN
import platform.posix.EBADF
import platform.posix.EBUSY
import platform.posix.EDQUOT
import platform.posix.EEXIST
import platform.posix.EINTR
import platform.posix.EINVAL
import platform.posix.EISDIR
import platform.posix.ELOOP
import platform.posix.EMLINK
import platform.posix.ENAMETOOLONG
import platform.posix.ENOENT
import platform.posix.ENOSPC
import platform.posix.ENOSYS
import platform.posix.ENOTDIR
import platform.posix.ENOTEMPTY
import platform.posix.ENOTSUP
import platform.posix.EOPNOTSUPP
import platform.posix.EPERM
import platform.posix.EROFS
import platform.posix.ETXTBSY
import platform.posix.EXDEV
import platform.posix.errno

private const val MAX_RETRIES: Int = 64

internal object MacosErrors {
    private val errors: Map<Int, FileError> = mapOf(
        ENOENT to FileError.NotFound,
        EEXIST to FileError.AlreadyExists,
        ENOTDIR to FileError.NotDirectory,
        EISDIR to FileError.IsDirectory,
        ENOTEMPTY to FileError.NotEmpty,
        EACCES to FileError.AccessDenied,
        EPERM to FileError.AccessDenied,
        ELOOP to FileError.LinkLoop,
        EMLINK to FileError.LinkLoop,
        EAGAIN to FileError.Locked,
        EBUSY to FileError.Busy,
        ETXTBSY to FileError.Busy,
        ENOSPC to FileError.NoSpace,
        EDQUOT to FileError.NoSpace,
        EROFS to FileError.ReadOnlyStore,
        EXDEV to FileError.CrossDevice,
        ENAMETOOLONG to FileError.NameTooLong,
        EBADF to FileError.Closed,
        ENOSYS to FileError.Unsupported,
        ENOTSUP to FileError.Unsupported,
        EOPNOTSUPP to FileError.Unsupported,
        EINVAL to FileError.InvalidPath,
    )

    fun failed(code: Int = errno): Raw.Failed = Raw.Failed(errors[code] ?: FileError.Failed, code)

    inline fun retried(call: () -> Long): Long {
        var attempt = 0
        var result = call()
        while (result < 0 && errno == EINTR && attempt < MAX_RETRIES) {
            attempt++
            result = call()
        }
        return result
    }

    inline fun <T> checked(call: () -> Long, value: (Long) -> T): Raw<T> {
        val result = retried(call)
        if (result < 0) return failed()
        return Raw.Ok(value(result))
    }
}
