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

package com.davils.katalog.core.file

/**
 * What an entry of a file system is.
 *
 * @since 1.0.0
 */
public enum class FileKind {
    /**
     * A regular file with content.
     *
     * @since 1.0.0
     */
    File,

    /**
     * A directory that holds other entries.
     *
     * @since 1.0.0
     */
    Directory,

    /**
     * A symbolic link, reported as itself and never followed by the file system.
     *
     * @since 1.0.0
     */
    SymbolicLink,

    /**
     * Anything else a provider reports, such as a device or a socket.
     *
     * @since 1.0.0
     */
    Other,
}
