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

package com.davils.katalog.core.ignore

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.internal.grammar.Names
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.RelativePath
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * The entries a refresh and a walk leave out, such as `.git` or build output.
 *
 * An entry is ignored when one of its names is one of [names] or when a glob of [patterns] matches its path below the
 * root of its mount; everything below an ignored directory is ignored as well, so a refresh never lists it. Names
 * and patterns compare under the case sensitivity of the mount; a pattern that is no glob once folded falls back to
 * comparing exactly. A walk and a refresh leave ignored entries, and what lies below them, out; a direct
 * [com.davils.katalog.core.FileSystem.list] of a directory still shows them, because the snapshot records them only
 * as ignored. Ignore rules deny nothing; use access rules to deny.
 *
 * Ignore rules are immutable and safe to share between threads.
 *
 * @since 1.0.0
 */
public class IgnoreRules internal constructor(names: List<String>, patterns: List<String>) : Validatable {
    /**
     * The ignored names, in the order they were declared.
     *
     * @since 1.0.0
     */
    public val names: List<String> = names.distinct().immutableList()

    /**
     * The ignored patterns, in the order they were declared.
     *
     * @since 1.0.0
     */
    public val patterns: List<String> = patterns.distinct().immutableList()

    private val globs: Map<CaseSensitivity, List<Glob>> = CaseSensitivity.entries.associateWith { sensitivity ->
        this.patterns.mapNotNull { pattern -> Glob.parseOrNull(pattern, sensitivity) ?: Glob.parseOrNull(pattern) }
    }

    private val facts: List<Any> get() = listOf(names, patterns)

    /**
     * Whether there is no rule at all.
     *
     * @since 1.0.0
     */
    public val isEmpty: Boolean get() = names.isEmpty() && patterns.isEmpty()

    /**
     * Tells whether the entry at [path] is ignored on a mount with [sensitivity].
     *
     * @param path the path below the root of the mount.
     * @param sensitivity the case sensitivity of the mount; [CaseSensitivity.Sensitive] by default.
     * @return `true` if a name or a glob matches.
     * @since 1.0.0
     */
    public fun matches(path: RelativePath, sensitivity: CaseSensitivity = CaseSensitivity.Sensitive): Boolean {
        val folded = names.map { name -> sensitivity.fold(name) }.toSet()
        val isNamed = path.segments.any { segment -> sensitivity.fold(segment) in folded }
        return isNamed || globs.getValue(sensitivity).any { glob -> glob.matches(path) }
    }

    /**
     * Returns the rules of both this and [other].
     *
     * @param other the rules to add.
     * @return the joined rules.
     * @since 1.0.0
     */
    public operator fun plus(other: IgnoreRules): IgnoreRules = IgnoreRules(
        names = names + other.names,
        patterns = patterns + other.patterns,
    )

    override fun ValidationScope.validate() {
        if (names.size + patterns.size > FileSystemLimits.MAX_IGNORE_RULES) {
            fail(
                ::names,
                "and the patterns hold more than ${FileSystemLimits.MAX_IGNORE_RULES} rules",
                FileSystemViolationCodes.TOO_MANY,
            )
        }
        names.filterNot { name -> Names.isName(name) }.forEach { name ->
            fail(
                ::names,
                "holds ${SafeText.quoted(name)}, which is no single name",
                FileSystemViolationCodes.INVALID_NAME,
            )
        }
        patterns.forEach { pattern ->
            val problem = Glob.problemOf(pattern) ?: return@forEach
            fail(
                ::patterns,
                "holds ${SafeText.quoted(pattern)}, which is no glob: $problem",
                FileSystemViolationCodes.INVALID_GLOB,
            )
        }
    }

    override fun equals(other: Any?): Boolean = other is IgnoreRules && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "IgnoreRules(names=${names.size}, patterns=${patterns.size})"

    /**
     * Holds the empty rules.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The rules that ignore nothing.
         *
         * @since 1.0.0
         */
        public val NONE: IgnoreRules = IgnoreRules(emptyList(), emptyList())
    }
}
