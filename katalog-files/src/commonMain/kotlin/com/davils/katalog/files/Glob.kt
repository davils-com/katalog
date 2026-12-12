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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files

import com.davils.katalog.files.internal.path.GlobMatcher
import com.davils.katalog.files.internal.path.GlobSegment
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A pattern of names that a [FilePath] [matches], created by [glob].
 *
 * A glob is matched against the [names][FilePath.names] of a path, never against its root, and names are separated
 * by `/` on every style. `*` stands for any run of characters within one name, dots included, `?` for one
 * character, `[abc]`, `[a-z]` and `[!a-z]` for one character of a class, `**` as a whole name for any number of
 * names, none included, and `{a,b}` for one of its alternatives. `\` escapes the character after it. Letters are
 * compared exactly, case included, as paths are.
 *
 * Matching runs in time linear in the length of the path, whatever the pattern holds: it simulates every position of
 * the pattern at once instead of backtracking, and never uses a regular expression, so a hostile path or pattern cannot
 * make it slow. A glob is immutable, safe to share between threads and exists on every target, Wasm included.
 *
 * @property pattern the pattern as it was given.
 * @since 2.0.0
 */
public class Glob internal constructor(
    public val pattern: String,
    private val alternatives: List<List<GlobSegment>>,
) {
    /**
     * Returns whether the names of [path] match this pattern.
     *
     * @param path the path to test; its root is ignored.
     * @return `true` if one alternative of the pattern matches every name of [path].
     * @since 2.0.0
     */
    public fun matches(path: FilePath): Boolean =
        alternatives.any { segments -> GlobMatcher.matches(segments, path.names) }

    override fun equals(other: Any?): Boolean = other is Glob && pattern == other.pattern

    override fun hashCode(): Int = pattern.hashCode()

    override fun toString(): String = "Glob(${SafeText.quoted(pattern)})"
}
