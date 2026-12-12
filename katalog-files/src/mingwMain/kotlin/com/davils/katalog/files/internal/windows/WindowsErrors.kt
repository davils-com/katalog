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
import platform.windows.ERROR_ACCESS_DENIED
import platform.windows.ERROR_ALREADY_EXISTS
import platform.windows.ERROR_BAD_PATHNAME
import platform.windows.ERROR_BUSY
import platform.windows.ERROR_CANT_RESOLVE_FILENAME
import platform.windows.ERROR_DIRECTORY
import platform.windows.ERROR_DIR_NOT_EMPTY
import platform.windows.ERROR_DISK_FULL
import platform.windows.ERROR_FILENAME_EXCED_RANGE
import platform.windows.ERROR_FILE_EXISTS
import platform.windows.ERROR_FILE_NOT_FOUND
import platform.windows.ERROR_HANDLE_DISK_FULL
import platform.windows.ERROR_INVALID_FUNCTION
import platform.windows.ERROR_INVALID_HANDLE
import platform.windows.ERROR_INVALID_NAME
import platform.windows.ERROR_INVALID_PARAMETER
import platform.windows.ERROR_LOCK_VIOLATION
import platform.windows.ERROR_NONE_MAPPED
import platform.windows.ERROR_NOT_A_REPARSE_POINT
import platform.windows.ERROR_NOT_READY
import platform.windows.ERROR_NOT_SAME_DEVICE
import platform.windows.ERROR_NOT_SUPPORTED
import platform.windows.ERROR_PATH_NOT_FOUND
import platform.windows.ERROR_PRIVILEGE_NOT_HELD
import platform.windows.ERROR_SHARING_VIOLATION
import platform.windows.ERROR_WRITE_PROTECT
import platform.windows.GetLastError

internal object WindowsErrors {
    private val errors: Map<Int, FileError> = mapOf(
        ERROR_FILE_NOT_FOUND to FileError.NotFound,
        ERROR_PATH_NOT_FOUND to FileError.NotFound,
        ERROR_NONE_MAPPED to FileError.NotFound,
        ERROR_NOT_READY to FileError.NotFound,
        ERROR_FILE_EXISTS to FileError.AlreadyExists,
        ERROR_ALREADY_EXISTS to FileError.AlreadyExists,
        ERROR_DIRECTORY to FileError.NotDirectory,
        ERROR_DIR_NOT_EMPTY to FileError.NotEmpty,
        ERROR_NOT_A_REPARSE_POINT to FileError.NotLink,
        ERROR_ACCESS_DENIED to FileError.AccessDenied,
        ERROR_PRIVILEGE_NOT_HELD to FileError.AccessDenied,
        ERROR_CANT_RESOLVE_FILENAME to FileError.LinkLoop,
        ERROR_LOCK_VIOLATION to FileError.Locked,
        ERROR_SHARING_VIOLATION to FileError.Busy,
        ERROR_BUSY to FileError.Busy,
        ERROR_DISK_FULL to FileError.NoSpace,
        ERROR_HANDLE_DISK_FULL to FileError.NoSpace,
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

    fun code(): Int = GetLastError().toInt()

    fun failed(code: Int = code()): Raw.Failed = Raw.Failed(errors[code] ?: FileError.Failed, code)

    inline fun <T> checked(isDone: Boolean, value: () -> T): Raw<T> {
        if (!isDone) return failed()
        return Raw.Ok(value())
    }
}
