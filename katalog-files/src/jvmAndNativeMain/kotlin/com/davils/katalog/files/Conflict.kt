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
 * What a copy does with an entry that exists at its target, returned by `onConflict { }` in [CopyOptions].
 *
 * @since 2.0.0
 */
public enum class Conflict {
    /**
     * Replace the entry at the target, a directory with everything in it.
     *
     * @since 2.0.0
     */
    Overwrite,

    /**
     * Keep the entry at the target and copy nothing in its place.
     *
     * @since 2.0.0
     */
    Skip,

    /**
     * Stop the copy with [FileError.AlreadyExists]; the default without `overwrite()`.
     *
     * @since 2.0.0
     */
    Fail,
}
