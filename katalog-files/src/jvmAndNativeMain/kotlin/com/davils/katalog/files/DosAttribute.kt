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
 * An attribute of a file on Windows, the counterpart of `java.nio.file.attribute.DosFileAttributes`.
 *
 * @since 2.0.0
 */
public enum class DosAttribute {
    /**
     * The file may not be written or deleted.
     *
     * @since 2.0.0
     */
    ReadOnly,

    /**
     * The file is not shown in an ordinary listing.
     *
     * @since 2.0.0
     */
    Hidden,

    /**
     * The file belongs to the operating system.
     *
     * @since 2.0.0
     */
    System,

    /**
     * The file is marked for the next backup.
     *
     * @since 2.0.0
     */
    Archive,
}
