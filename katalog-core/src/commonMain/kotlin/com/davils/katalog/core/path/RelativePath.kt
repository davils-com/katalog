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

package com.davils.katalog.core.path

import com.davils.katalog.core.internal.grammar.Names
import com.davils.katalog.core.internal.grammar.Parsed
import com.davils.katalog.core.internal.grammar.SEPARATOR
import com.davils.katalog.core.internal.grammar.Segments
import com.davils.katalog.core.internal.grammar.problemOrNull
import com.davils.katalog.core.internal.grammar.valueOrNull
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

/**
 * A path below a root, such as below the root of a mount or of an archive: a list of names, outermost first, written
 * with `/` between them.
 *
 * A relative path is always normalised: it never holds an empty name, `.` or `..`, a `/` inside a name, a control
 * character, an unpaired surrogate or a name that ends with `!`, and it has at most [FileSystemLimits.MAX_DEPTH]
 * names of at most [FileSystemLimits.MAX_NAME_LENGTH] characters each. Parsing resolves `.` and `..`, collapses
 * repeated separators and refuses a `..` that climbs above the root, so a relative path never leaves its root.
 *
 * Names are compared exactly; how a mount folds letter case and Unicode forms is decided by its [CaseSensitivity].
 * A relative path is immutable, safe to share between threads and exists on the JVM, on Wasm and on Kotlin/Native.
 *
 * @since 1.0.0
 */
public class RelativePath private constructor(segments: List<String>) : Comparable<RelativePath> {
    /**
     * The names of the path, outermost first; empty for the root.
     *
     * @since 1.0.0
     */
    public val segments: List<String> = segments.immutableList()

    private val text: String = segments.joinToString(separator = SEPARATOR.toString())

    /**
     * Whether the path is the root, with no names.
     *
     * @since 1.0.0
     */
    public val isEmpty: Boolean get() = segments.isEmpty()

    /**
     * The number of names of the path.
     *
     * @since 1.0.0
     */
    public val depth: Int get() = segments.size

    /**
     * The last name of the path, or `null` for the root.
     *
     * @since 1.0.0
     */
    public val name: String? get() = segments.lastOrNull()

    /**
     * The path one level up, or `null` for the root.
     *
     * @since 1.0.0
     */
    public val parent: RelativePath?
        get() {
            if (isEmpty) return null
            return RelativePath(segments.dropLast(1))
        }

    /**
     * The path one level up, or the root itself for the root.
     *
     * @since 1.0.0
     */
    public val parentOrRoot: RelativePath get() = parent ?: this

    /**
     * Returns the path of [text] read relative to this path, where `..` may climb up to the root but not above it.
     *
     * @param text the relative text, such as `docs/../readme.md`.
     * @return the normalised path.
     * @throws IllegalArgumentException if the result breaks a rule of a relative path; the message names the
     * [PathProblem] and shows the text escaped and shortened.
     * @since 1.0.0
     */
    public fun resolve(text: String): RelativePath = valid(text, Segments.normalise(text, segments))

    /**
     * Returns the path of [text] read relative to this path, or `null` if the result breaks a rule.
     *
     * @param text the relative text.
     * @return the normalised path, or `null`.
     * @since 1.0.0
     */
    public fun resolveOrNull(text: String): RelativePath? {
        val segments = Segments.normalise(text, segments).valueOrNull() ?: return null
        return RelativePath(segments)
    }

    /**
     * Returns the path of [other] below this path.
     *
     * @param other the path to append.
     * @return the joined path.
     * @throws IllegalArgumentException if the joined path has more than [FileSystemLimits.MAX_DEPTH] names.
     * @since 1.0.0
     */
    public fun resolve(other: RelativePath): RelativePath {
        val joined = segments + other.segments
        require(joined.size <= FileSystemLimits.MAX_DEPTH) { "The joined path has too many names" }
        return RelativePath(joined)
    }

    /**
     * Returns the path of the single name [name] below this path.
     *
     * @param name the name of the child.
     * @return the path of the child.
     * @throws IllegalArgumentException if [name] is no single name or the path would be too deep.
     * @since 1.0.0
     */
    public fun child(name: String): RelativePath {
        val problem = Names.problemOf(name)
        problem?.let { found ->
            throw IllegalArgumentException("${SafeText.quoted(name)} is no single name: ${found.name}")
        }
        return resolve(RelativePath(listOf(name)))
    }

    /**
     * Tells whether this path is [prefix] or lies below it.
     *
     * @param prefix the path that may contain this one.
     * @return `true` if this path starts with every name of [prefix].
     * @since 1.0.0
     */
    public fun startsWith(prefix: RelativePath): Boolean {
        if (segments.size < prefix.segments.size) return false
        return segments.subList(fromIndex = 0, toIndex = prefix.segments.size) == prefix.segments
    }

    /**
     * Returns the names that lead from [base] to this path, or `null` if this path does not lie below [base].
     *
     * @param base the path to start from.
     * @return the path below [base], the root for [base] itself.
     * @since 1.0.0
     */
    public fun relativeTo(base: RelativePath): RelativePath? {
        if (!startsWith(base)) return null
        return RelativePath(segments.drop(base.segments.size))
    }

    /**
     * Returns the path without its first [count] names.
     *
     * @param count how many names to drop; at most [depth].
     * @return the shorter path.
     * @throws IllegalArgumentException if [count] is negative.
     * @since 1.0.0
     */
    public fun drop(count: Int): RelativePath = RelativePath(segments.drop(count))

    /**
     * Compares the paths name by name, a shorter path first where one starts the other.
     *
     * @param other the path to compare with.
     * @return the order of the two paths.
     * @since 1.0.0
     */
    override fun compareTo(other: RelativePath): Int {
        val shared = minOf(a = segments.size, b = other.segments.size)
        val order = (0 until shared).firstNotNullOfOrNull { index ->
            segments[index].compareTo(other.segments[index]).takeIf { found -> found != 0 }
        }
        return order ?: segments.size.compareTo(other.segments.size)
    }

    override fun equals(other: Any?): Boolean = other is RelativePath && segments == other.segments

    override fun hashCode(): Int = segments.hashCode()

    /**
     * Returns the names joined with `/`, such as `docs/readme.md`, or an empty text for the root.
     *
     * The text holds the names as they are; a message that shows it writes it through `SafeText`.
     *
     * @return the text of the path.
     * @since 1.0.0
     */
    override fun toString(): String = text

    /**
     * Parses and creates relative paths.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The root, the path without names.
         *
         * @since 1.0.0
         */
        public val EMPTY: RelativePath = RelativePath(emptyList())

        /**
         * Parses [text] as a relative path; a leading `/` is ignored.
         *
         * @param text the text, such as `docs/readme.md`.
         * @return the normalised path.
         * @throws IllegalArgumentException if [text] breaks a rule of a relative path.
         * @since 1.0.0
         */
        public fun parse(text: String): RelativePath = EMPTY.resolve(text)

        /**
         * Parses [text] as a relative path, or returns `null` if it breaks a rule.
         *
         * @param text the text.
         * @return the normalised path, or `null`.
         * @since 1.0.0
         */
        public fun parseOrNull(text: String): RelativePath? = EMPTY.resolveOrNull(text)

        /**
         * Returns why [text] is no relative path, or `null` if it is one.
         *
         * @param text the text.
         * @return the problem, or `null`.
         * @since 1.0.0
         */
        public fun problemOf(text: String): PathProblem? = Segments.normalise(text, emptyList()).problemOrNull()

        /**
         * Returns the path of [segments], each a single name.
         *
         * @param segments the names, outermost first.
         * @return the path.
         * @throws IllegalArgumentException if a name is no single name or there are too many names.
         * @since 1.0.0
         */
        public fun of(segments: List<String>): RelativePath {
            val problem = Segments.validated(segments)
            problem?.let { found -> throw IllegalArgumentException("The names are no relative path: ${found.name}") }
            return RelativePath(segments)
        }

        /**
         * Returns the path of [segments], each a single name.
         *
         * @param segments the names, outermost first.
         * @return the path.
         * @throws IllegalArgumentException if a name is no single name or there are too many names.
         * @since 1.0.0
         */
        public fun of(vararg segments: String): RelativePath = of(segments.asList())

        internal fun trusted(segments: List<String>): RelativePath = RelativePath(segments)

        private fun valid(text: String, parsed: Parsed<List<String>, PathProblem>): RelativePath = when (parsed) {
            is Parsed.Valid -> {
                RelativePath(parsed.value)
            }

            is Parsed.Invalid -> {
                throw IllegalArgumentException(
                    "${SafeText.quoted(text)} is no relative path: ${parsed.problem}",
                )
            }
        }
    }
}
