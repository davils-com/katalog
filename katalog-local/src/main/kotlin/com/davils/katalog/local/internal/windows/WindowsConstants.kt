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

package com.davils.katalog.local.internal.windows

internal object WindowsConstants {
    const val FILE_READ_DATA: Int = 0x1
    const val FILE_WRITE_DATA: Int = 0x2
    const val FILE_APPEND_DATA: Int = 0x4
    const val FILE_TRAVERSE: Int = 0x20
    const val FILE_READ_ATTRIBUTES: Int = 0x80
    const val FILE_WRITE_ATTRIBUTES: Int = 0x100
    const val DELETE: Int = 0x10000
    const val READ_CONTROL: Int = 0x20000
    const val SYNCHRONIZE: Int = 0x100000

    const val FILE_OPEN: Int = 1
    const val FILE_CREATE: Int = 2
    const val FILE_OPEN_IF: Int = 3

    const val FILE_DIRECTORY_FILE: Int = 0x1
    const val FILE_SYNCHRONOUS_IO_NONALERT: Int = 0x20
    const val FILE_NON_DIRECTORY_FILE: Int = 0x40
    const val FILE_OPEN_REPARSE_POINT: Int = 0x200000

    const val OBJ_CASE_INSENSITIVE: Int = 0x40
    const val OBJ_DONT_REPARSE: Int = 0x1000

    const val ATTRIBUTE_READONLY: Int = 0x1
    const val ATTRIBUTE_DIRECTORY: Int = 0x10
    const val ATTRIBUTE_REPARSE_POINT: Int = 0x400

    const val TAG_MOUNT_POINT: Int = 0xA0000003L.toInt()
    const val TAG_SYMLINK: Int = 0xA000000CL.toInt()
    const val TAG_NAME_SURROGATE: Int = 0x20000000

    const val SYMLINK_FLAG_RELATIVE: Int = 0x1

    const val ERROR_INVALID_PARAMETER: Long = 87
    const val ERROR_NO_MORE_FILES: Long = 18
    const val ERROR_LOCK_VIOLATION: Long = 33
    const val ERROR_OPERATION_ABORTED: Long = 995
    const val ERROR_NOTIFY_ENUM_DIR: Long = 1022
}
