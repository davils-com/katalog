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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.map

internal object NtErrors {
    const val ERROR_INVALID_FUNCTION: Int = 1
    const val ERROR_FILE_NOT_FOUND: Int = 2
    const val ERROR_PATH_NOT_FOUND: Int = 3
    const val ERROR_ACCESS_DENIED: Int = 5
    const val ERROR_INVALID_HANDLE: Int = 6
    const val ERROR_NOT_SAME_DEVICE: Int = 17
    const val ERROR_NO_MORE_FILES: Int = 18
    const val ERROR_WRITE_PROTECT: Int = 19
    const val ERROR_NOT_READY: Int = 21
    const val ERROR_SHARING_VIOLATION: Int = 32
    const val ERROR_LOCK_VIOLATION: Int = 33
    const val ERROR_HANDLE_DISK_FULL: Int = 39
    const val ERROR_NOT_SUPPORTED: Int = 50
    const val ERROR_FILE_EXISTS: Int = 80
    const val ERROR_INVALID_PARAMETER: Int = 87
    const val ERROR_DISK_FULL: Int = 112
    const val ERROR_INVALID_NAME: Int = 123
    const val ERROR_DIR_NOT_EMPTY: Int = 145
    const val ERROR_NOT_LOCKED: Int = 158
    const val ERROR_BAD_PATHNAME: Int = 161
    const val ERROR_BUSY: Int = 170
    const val ERROR_ALREADY_EXISTS: Int = 183
    const val ERROR_FILENAME_EXCED_RANGE: Int = 206
    const val ERROR_DIRECTORY: Int = 267
    const val ERROR_DIRECTORY_NOT_SUPPORTED: Int = 336
    const val ERROR_STOPPED_ON_SYMLINK: Int = 681
    const val ERROR_IO_PENDING: Int = 997
    const val ERROR_DISK_QUOTA_EXCEEDED: Int = 1295
    const val ERROR_PRIVILEGE_NOT_HELD: Int = 1314
    const val ERROR_NONE_MAPPED: Int = 1332
    const val ERROR_CANT_ACCESS_FILE: Int = 1920
    const val ERROR_CANT_RESOLVE_FILENAME: Int = 1921
    const val ERROR_NOT_A_REPARSE_POINT: Int = 4390
    const val ERROR_REPARSE_POINT_ENCOUNTERED: Int = 4395

    private val errors: Map<Int, FileError> = mapOf(
        ERROR_FILE_NOT_FOUND to FileError.NotFound,
        ERROR_PATH_NOT_FOUND to FileError.NotFound,
        ERROR_NONE_MAPPED to FileError.NotFound,
        ERROR_NOT_READY to FileError.NotFound,
        ERROR_FILE_EXISTS to FileError.AlreadyExists,
        ERROR_ALREADY_EXISTS to FileError.AlreadyExists,
        ERROR_DIRECTORY to FileError.NotDirectory,
        ERROR_DIRECTORY_NOT_SUPPORTED to FileError.IsDirectory,
        ERROR_DIR_NOT_EMPTY to FileError.NotEmpty,
        ERROR_NOT_A_REPARSE_POINT to FileError.NotLink,
        ERROR_ACCESS_DENIED to FileError.AccessDenied,
        ERROR_PRIVILEGE_NOT_HELD to FileError.AccessDenied,
        ERROR_CANT_RESOLVE_FILENAME to FileError.LinkLoop,
        ERROR_CANT_ACCESS_FILE to FileError.LinkLoop,
        ERROR_STOPPED_ON_SYMLINK to FileError.LinkLoop,
        ERROR_REPARSE_POINT_ENCOUNTERED to FileError.LinkLoop,
        ERROR_LOCK_VIOLATION to FileError.Locked,
        ERROR_SHARING_VIOLATION to FileError.Busy,
        ERROR_BUSY to FileError.Busy,
        ERROR_DISK_FULL to FileError.NoSpace,
        ERROR_HANDLE_DISK_FULL to FileError.NoSpace,
        ERROR_DISK_QUOTA_EXCEEDED to FileError.NoSpace,
        ERROR_WRITE_PROTECT to FileError.ReadOnlyStore,
        ERROR_NOT_SAME_DEVICE to FileError.CrossDevice,
        ERROR_FILENAME_EXCED_RANGE to FileError.NameTooLong,
        ERROR_INVALID_NAME to FileError.InvalidPath,
        ERROR_BAD_PATHNAME to FileError.InvalidPath,
        ERROR_INVALID_PARAMETER to FileError.InvalidPath,
        ERROR_INVALID_HANDLE to FileError.Closed,
        ERROR_NOT_SUPPORTED to FileError.Unsupported,
        ERROR_INVALID_FUNCTION to FileError.Unsupported,
    )

    fun errorOf(code: Int): FileError = errors[code] ?: FileError.Failed

    fun codeOf(result: Long): Int = (-result.coerceIn(minimumValue = -Int.MAX_VALUE.toLong(), maximumValue = 0)).toInt()

    fun decoded(result: Long): Raw<Long> {
        if (result >= 0) return Raw.Ok(result)
        val code = codeOf(result)
        return Raw.Failed(errorOf(code), code)
    }

    fun unit(result: Long): Raw<Unit> = decoded(result).map { }
}
