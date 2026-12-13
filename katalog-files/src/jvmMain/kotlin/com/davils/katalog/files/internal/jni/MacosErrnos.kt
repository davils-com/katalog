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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FileError

internal object MacosErrnos {
    const val EPERM: Int = 1
    const val ENOENT: Int = 2
    const val EINTR: Int = 4
    const val EBADF: Int = 9
    const val EACCES: Int = 13
    const val EBUSY: Int = 16
    const val EEXIST: Int = 17
    const val EXDEV: Int = 18
    const val ENOTDIR: Int = 20
    const val EISDIR: Int = 21
    const val EINVAL: Int = 22
    const val ETXTBSY: Int = 26
    const val ENOSPC: Int = 28
    const val EROFS: Int = 30
    const val EMLINK: Int = 31
    const val EAGAIN: Int = 35
    const val ENOTSUP: Int = 45
    const val ELOOP: Int = 62
    const val ENAMETOOLONG: Int = 63
    const val ENOTEMPTY: Int = 66
    const val EDQUOT: Int = 69
    const val ENOSYS: Int = 78
    const val EOPNOTSUPP: Int = 102

    val errnos: Errnos = Errnos(
        interrupted = EINTR,
        invalid = EINVAL,
        noCall = ENOSYS,
        again = EAGAIN,
        denied = EACCES,
        badDescriptor = EBADF,
        readOnly = EROFS,
        linkRefusals = setOf(EPERM, ENOTSUP, EOPNOTSUPP, EXDEV),
        errors = mapOf(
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
        ),
    )
}
