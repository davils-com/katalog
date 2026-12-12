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
 * One right of the POSIX permissions, granted to the owner, the group or everyone else: `owner(read, write)` in
 * [PermissionsBuilder].
 *
 * @since 2.0.0
 */
public enum class Right {
    /**
     * Reading the file or listing the directory.
     *
     * @since 2.0.0
     */
    Read,

    /**
     * Writing the file or changing the entries of the directory.
     *
     * @since 2.0.0
     */
    Write,

    /**
     * Running the file or entering the directory.
     *
     * @since 2.0.0
     */
    Execute,
}
