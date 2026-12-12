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
 * Declares how `copyTo` copies a file, a link or a directory: `copyTo(target) { overwrite(); keepAttributes() }`.
 *
 * Without a declaration a copy refuses an entry at its target with [FileError.AlreadyExists], and the copy of a file
 * is staged next to its target and renamed into place, so that a reader never sees part of it. Directories that exist
 * on both sides are merged; a conflict is a file, a link or an entry of another type at the target.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class CopyOptions internal constructor() {
    internal var isOverwriting: Boolean = false
    internal var isKeepingAttributes: Boolean = false
    internal var isCreatingParents: Boolean = false
    private var decide: ((Entry) -> Conflict)? = null

    /**
     * Replaces an entry at the target, as [Conflict.Overwrite] does.
     *
     * @since 2.0.0
     */
    public fun overwrite() {
        isOverwriting = true
    }

    /**
     * Copies the times of modification and access and, on POSIX, the permissions as well.
     *
     * @since 2.0.0
     */
    public fun keepAttributes() {
        isKeepingAttributes = true
    }

    /**
     * Creates every missing directory on the way to the target first.
     *
     * @since 2.0.0
     */
    public fun createParents() {
        isCreatingParents = true
    }

    /**
     * Decides for every entry that exists at the target what happens to it; it takes precedence over [overwrite].
     *
     * @param decide receives the entry at the target and returns what happens to it; it runs in the context of the
     * disk and must not block.
     * @since 2.0.0
     */
    public fun onConflict(decide: (Entry) -> Conflict) {
        this.decide = decide
    }

    internal fun conflictOf(existing: Entry): Conflict {
        val fallback = Conflict.Overwrite.takeIf { isOverwriting } ?: Conflict.Fail
        return decide?.invoke(existing) ?: fallback
    }
}
