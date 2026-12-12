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

import com.davils.kore.core.annotation.DavilsDsl

/**
 * Declares how `moveTo` moves an entry: `moveTo(target) { overwrite(); allowCopy() }`.
 *
 * Without a declaration a move is one atomic rename of the operating system: it refuses an entry at its target with
 * [FileError.AlreadyExists] and a target on another file store with [FileError.CrossDevice].
 *
 * @since 2.0.0
 */
@DavilsDsl
public class MoveOptions internal constructor() {
    internal var isOverwriting: Boolean = false
    internal var isCopyAllowed: Boolean = false
    internal var isCreatingParents: Boolean = false

    /**
     * Replaces a file, a link or an empty directory at the target.
     *
     * @since 2.0.0
     */
    public fun overwrite() {
        isOverwriting = true
    }

    /**
     * Copies and deletes when the target lies on another file store, keeping the attributes; such a move is not
     * atomic, and a failure of the deletion removes the copy again.
     *
     * @since 2.0.0
     */
    public fun allowCopy() {
        isCopyAllowed = true
    }

    /**
     * Creates every missing directory on the way to the target first.
     *
     * @since 2.0.0
     */
    public fun createParents() {
        isCreatingParents = true
    }
}
