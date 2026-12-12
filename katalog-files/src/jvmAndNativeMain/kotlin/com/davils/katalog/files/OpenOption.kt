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
 * How [LocalFiles.open] opens a file, the counterpart of `java.nio.file.StandardOpenOption`.
 *
 * @since 2.0.0
 */
public enum class OpenOption {
    /**
     * Open for reading.
     *
     * @since 2.0.0
     */
    Read,

    /**
     * Open for writing.
     *
     * @since 2.0.0
     */
    Write,

    /**
     * Write every call at the end of the file, implies [Write].
     *
     * @since 2.0.0
     */
    Append,

    /**
     * Create the file if it does not exist.
     *
     * @since 2.0.0
     */
    Create,

    /**
     * Create the file and fail with [FileError.AlreadyExists] if it exists, without following a link in its place.
     *
     * @since 2.0.0
     */
    CreateNew,

    /**
     * Cut the file to length zero when it is opened for writing.
     *
     * @since 2.0.0
     */
    Truncate,

    /**
     * Write every change of the content and the metadata through to the disk.
     *
     * @since 2.0.0
     */
    Sync,

    /**
     * Write every change of the content through to the disk.
     *
     * @since 2.0.0
     */
    DataSync,

    /**
     * Fail with [FileError.LinkLoop] when the last name of the path is a symbolic link.
     *
     * @since 2.0.0
     */
    NoFollowLinks,
}
