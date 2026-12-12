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

package com.davils.katalog.directories

import com.davils.katalog.files.PathStyle

/**
 * Why a text is no [HostPath] of a [PathStyle].
 *
 * @since 1.0.0
 */
public enum class HostPathProblem {
    /**
     * The text is empty.
     *
     * @since 1.0.0
     */
    Empty,

    /**
     * The text is longer than [DirectoriesLimits.MAX_PATH_LENGTH].
     *
     * @since 1.0.0
     */
    TooLong,

    /**
     * The text names no absolute path: a relative path, a path relative to the current drive such as `C:name`, a
     * path relative to the root of the current drive such as `\name`, or a share without a name of its own.
     *
     * @since 1.0.0
     */
    NotAbsolute,

    /**
     * The text names a device or an object of the Windows object manager, such as `\\.\pipe\name`, `\??\C:\` or
     * `\\?\Volume{…}\`, instead of a location of a file system.
     *
     * @since 1.0.0
     */
    DeviceNamespace,

    /**
     * A name of the path is `..`. A host path never climbs, because whether `..` leaves a symbolic link depends on
     * the disk.
     *
     * @since 1.0.0
     */
    ParentName,

    /**
     * A name contains a character the operating system refuses or that hides what the name shows: a control
     * character, an unpaired surrogate, or on Windows one of `< > : " | ? *`.
     *
     * @since 1.0.0
     */
    InvalidCharacter,

    /**
     * A name is reserved for a device by Windows, such as `CON`, `NUL.txt`, `COM1`, `LPT²` or `CONIN$`.
     *
     * @since 1.0.0
     */
    ReservedName,

    /**
     * A name ends with a dot or a space, which Windows strips, so that two different names would name one file.
     *
     * @since 1.0.0
     */
    TrailingDotOrSpace,

    /**
     * A name is longer than [DirectoriesLimits.MAX_NAME_LENGTH]: UTF-8 bytes for [PathStyle.Posix], UTF-16 code
     * units for [PathStyle.Windows].
     *
     * @since 1.0.0
     */
    NameTooLong,
}
