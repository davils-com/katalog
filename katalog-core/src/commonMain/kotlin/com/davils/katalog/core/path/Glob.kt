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

import com.davils.katalog.core.internal.grammar.GlobCompiler
import com.davils.katalog.core.internal.grammar.GlobMatcher
import com.davils.katalog.core.internal.grammar.GlobStep
import com.davils.katalog.core.internal.grammar.Parsed
import com.davils.katalog.core.internal.grammar.problemOrNull
import com.davils.katalog.core.internal.grammar.valueOrNull
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

private const val MATCH_ALL_PATTERN: String = "**"

/**
 * A pattern over the names of a path, such as `docs` followed by `**` and `*.md`.
 *
 * A pattern is split at `/` into segments, each matching one name: `**` matches any number of names, `*` any run of
 * characters within a name, `?` one character, `[a-z]` one character of a class and `[!a-z]` one character outside
 * it, `{md,txt}` one of the alternatives, and `\` takes the next character as it is. Groups do not nest, and a
 * segment without wildcards must be a valid name.
 *
 * Matching runs a compiled automaton over the names and never backtracks, so it takes time linear in the length of
 * the path for every pattern; a pattern has at most [FileSystemLimits.MAX_GLOB_LENGTH] characters and at most
 * [FileSystemLimits.MAX_GLOB_ANY_DEPTH] `**` segments. A glob matches under its [sensitivity]: the pattern and every
 * name are folded with [CaseSensitivity.fold] before they are compared. No regular expression is involved.
 *
 * A glob is immutable, safe to share between threads and exists on the JVM, on Wasm and on Kotlin/Native.
 *
 * @since 1.0.0
 */
public class Glob private constructor(
    /**
     * The pattern as it was declared.
     *
     * @since 1.0.0
     */
    public val pattern: String,
    /**
     * How names are compared with the pattern.
     *
     * @since 1.0.0
     */
    public val sensitivity: CaseSensitivity,
    private val steps: List<GlobStep>,
) {
    /**
     * Whether every segment of the pattern is a plain name, so that the glob matches exactly one path.
     *
     * @since 1.0.0
     */
    public val isLiteral: Boolean get() = steps.all { step -> step is GlobStep.Literal }

    /**
     * The names, folded under [sensitivity], that every match starts with: the plain names before the first segment
     * with a wildcard.
     *
     * @since 1.0.0
     */
    public val literalPrefix: RelativePath
        get() {
            val names = steps.takeWhile { step -> step is GlobStep.Literal }
            return RelativePath.trusted(names.map { step -> (step as GlobStep.Literal).name }.immutableList())
        }

    private val facts: List<Any> get() = listOf(pattern, sensitivity)

    /**
     * Tells whether the names of [path] match the pattern.
     *
     * @param path the path below a root.
     * @return `true` if the path matches.
     * @since 1.0.0
     */
    public fun matches(path: RelativePath): Boolean = matchesNames(path.segments)

    /**
     * Tells whether the names of [path] over all its layers match the pattern; the scheme is not part of the match.
     *
     * @param path the path.
     * @return `true` if the path matches.
     * @since 1.0.0
     */
    public fun matches(path: Path): Boolean = matchesNames(path.segments)

    /**
     * Tells whether the single name [name] matches the pattern.
     *
     * @param name the name.
     * @return `true` if the pattern has one segment and [name] matches it.
     * @since 1.0.0
     */
    public fun matchesName(name: String): Boolean = matchesNames(listOf(name))

    private fun matchesNames(names: List<String>): Boolean =
        GlobMatcher.matches(steps, names.map { name -> sensitivity.fold(name) })

    override fun equals(other: Any?): Boolean = other is Glob && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the pattern escaped and shortened by `SafeText`.
     *
     * @return the escaped pattern.
     * @since 1.0.0
     */
    override fun toString(): String = SafeText.quoted(pattern)

    /**
     * Parses and checks globs.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The glob `**`, which matches every path.
         *
         * @since 1.0.0
         */
        public val MATCH_ALL: Glob = parse(MATCH_ALL_PATTERN)

        /**
         * Parses [pattern] as a glob that compares names under [sensitivity].
         *
         * @param pattern the pattern, such as `docs` followed by `**` and `*.md`.
         * @param sensitivity how names are compared; [CaseSensitivity.Sensitive] by default.
         * @return the compiled glob.
         * @throws IllegalArgumentException if [pattern] is no glob; the message names the [GlobProblem] and shows the
         * pattern escaped and shortened.
         * @since 1.0.0
         */
        public fun parse(pattern: String, sensitivity: CaseSensitivity = CaseSensitivity.Sensitive): Glob =
            when (val compiled = GlobCompiler.compile(pattern, sensitivity)) {
                is Parsed.Valid -> {
                    Glob(pattern, sensitivity, compiled.value)
                }

                is Parsed.Invalid -> {
                    throw IllegalArgumentException(
                        "${SafeText.quoted(pattern)} is no glob: ${compiled.problem}",
                    )
                }
            }

        /**
         * Parses [pattern] as a glob, or returns `null` if it is none.
         *
         * @param pattern the pattern.
         * @param sensitivity how names are compared; [CaseSensitivity.Sensitive] by default.
         * @return the compiled glob, or `null`.
         * @since 1.0.0
         */
        public fun parseOrNull(pattern: String, sensitivity: CaseSensitivity = CaseSensitivity.Sensitive): Glob? {
            val steps = GlobCompiler.compile(pattern, sensitivity).valueOrNull() ?: return null
            return Glob(pattern, sensitivity, steps)
        }

        /**
         * Returns why [pattern] is no glob under [sensitivity], or `null` if it is one.
         *
         * A pattern can be valid under one sensitivity and not under another, such as `[Z-a]`, whose range ends
         * before it starts once the pattern is lowered.
         *
         * @param pattern the pattern.
         * @param sensitivity how names are compared; [CaseSensitivity.Sensitive] by default.
         * @return the problem, or `null`.
         * @since 1.0.0
         */
        public fun problemOf(pattern: String, sensitivity: CaseSensitivity = CaseSensitivity.Sensitive): GlobProblem? =
            GlobCompiler.compile(pattern, sensitivity).problemOrNull()
    }
}
