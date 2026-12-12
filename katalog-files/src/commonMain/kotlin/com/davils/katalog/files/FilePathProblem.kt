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

package com.davils.katalog.files

/**
 * Why a text is no [FilePath] of a [PathStyle], or a name no name of it.
 *
 * @since 2.0.0
 */
public enum class FilePathProblem {
    /**
     * The text is longer than [FileLimits.MAX_PATH_LENGTH], or a `file:` URI longer than [FileLimits.MAX_URI_LENGTH].
     *
     * @since 2.0.0
     */
    TooLong,

    /**
     * The root of a Windows path is incomplete, such as a share without a server or a name, or names `.` or `..`.
     *
     * @since 2.0.0
     */
    InvalidRoot,

    /**
     * The text names the device namespace of Windows, such as `\\.\` or `\??\`, or a long path that is no drive
     * and no share, such as `\\?\GLOBALROOT`.
     *
     * @since 2.0.0
     */
    DeviceNamespace,

    /**
     * A name is empty where a single name is expected.
     *
     * @since 2.0.0
     */
    EmptyName,

    /**
     * A name holds a character its style refuses: NUL or an unpaired surrogate everywhere, and on Windows also a
     * control character or one of `< > : " | ? *`.
     *
     * @since 2.0.0
     */
    InvalidCharacter,

    /**
     * A Windows name is reserved for a device, such as `CON`, `NUL.txt`, `COM1` or `LPT²`, in any letter case.
     *
     * @since 2.0.0
     */
    ReservedName,

    /**
     * A Windows name ends with a dot or a space, which Windows would drop.
     *
     * @since 2.0.0
     */
    TrailingDotOrSpace,

    /**
     * A name is longer than [FileLimits.MAX_NAME_LENGTH].
     *
     * @since 2.0.0
     */
    NameTooLong,

    /**
     * The text is no `file:` URI of an absolute path: another scheme, a query or a fragment, a broken escape, bytes
     * that are no UTF-8, a host on a POSIX path or a Windows path without a drive or a share.
     *
     * @since 2.0.0
     */
    InvalidUri,
}
