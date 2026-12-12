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
 * Why an operation of a [Disk] failed, as [FileException.error] tells; [FileException.remedy] says what to do
 * about it.
 *
 * @since 2.0.0
 */
public enum class FileError {
    /**
     * The path, or a directory on the way to it, does not exist.
     *
     * @since 2.0.0
     */
    NotFound,

    /**
     * An entry exists where the operation creates one.
     *
     * @since 2.0.0
     */
    AlreadyExists,

    /**
     * A directory was expected, but the entry is none.
     *
     * @since 2.0.0
     */
    NotDirectory,

    /**
     * The entry is a directory where a file was expected.
     *
     * @since 2.0.0
     */
    IsDirectory,

    /**
     * The directory still has entries.
     *
     * @since 2.0.0
     */
    NotEmpty,

    /**
     * The entry is not a symbolic link.
     *
     * @since 2.0.0
     */
    NotLink,

    /**
     * The operating system refused the access.
     *
     * @since 2.0.0
     */
    AccessDenied,

    /**
     * Symbolic links led in a circle or past the number of links the operating system follows, or a link was met where
     * none may be followed.
     *
     * @since 2.0.0
     */
    LinkLoop,

    /**
     * A lock of another holder covers the file.
     *
     * @since 2.0.0
     */
    Locked,

    /**
     * The entry is in use by another process, as Windows reports for a file that is open without sharing.
     *
     * @since 2.0.0
     */
    Busy,

    /**
     * The disk or the quota of the user is full.
     *
     * @since 2.0.0
     */
    NoSpace,

    /**
     * The file store is mounted read-only.
     *
     * @since 2.0.0
     */
    ReadOnlyStore,

    /**
     * The operation would move an entry to another file store, which is no atomic rename.
     *
     * @since 2.0.0
     */
    CrossDevice,

    /**
     * A name or a path is longer than the operating system takes.
     *
     * @since 2.0.0
     */
    NameTooLong,

    /**
     * The path does not belong to this disk: another [PathStyle], a root that is no root of it or a name that is no
     * single name.
     *
     * @since 2.0.0
     */
    InvalidPath,

    /**
     * An operation inside [DiskDirectory.confined] would leave its directory, through `..`, an absolute path or a
     * link.
     *
     * @since 2.0.0
     */
    ConfinementBreach,

    /**
     * The content of the file is no UTF-8 text.
     *
     * @since 2.0.0
     */
    MalformedText,

    /**
     * The operation would grow past a limit of [DiskLimits] or of a [FileLimits].
     *
     * @since 2.0.0
     */
    LimitExceeded,

    /**
     * A bounded wait, such as for a lock, ran out.
     *
     * @since 2.0.0
     */
    Timeout,

    /**
     * The channel, the directory or the lock was closed.
     *
     * @since 2.0.0
     */
    Closed,

    /**
     * The operating system or the backend does not offer the operation, such as POSIX permissions on Windows.
     *
     * @since 2.0.0
     */
    Unsupported,

    /**
     * Any other failure of the operating system; [FileException.systemCode] holds its code where one is known.
     *
     * @since 2.0.0
     */
    Failed,
}
