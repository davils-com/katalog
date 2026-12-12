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
 * What an entry of the disk is.
 *
 * @since 2.0.0
 */
public enum class FileType {
    /**
     * A regular file with content.
     *
     * @since 2.0.0
     */
    RegularFile,

    /**
     * A directory.
     *
     * @since 2.0.0
     */
    Directory,

    /**
     * A symbolic link, reported only when links are not followed.
     *
     * @since 2.0.0
     */
    SymbolicLink,

    /**
     * Anything else, such as a device, a socket, a pipe or a reparse point of Windows that is no link.
     *
     * @since 2.0.0
     */
    Other,
}
