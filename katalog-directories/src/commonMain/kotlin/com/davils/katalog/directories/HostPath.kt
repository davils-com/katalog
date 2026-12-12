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

package com.davils.katalog.directories

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

private const val EXTENDED_PREFIX: String = """\\?\"""
private const val EXTENDED_SHARE_PREFIX: String = """\\?\UNC\"""
private const val SHARE_PREFIX: String = """\\"""

/**
 * An absolute path of the operating system, written in the [style] of that system and usable without any file system
 * of Katalog.
 *
 * A host path is always absolute and always normalised: separators are collapsed, `.` names are dropped and `/` is
 * read as `\` on Windows. It never holds `..`, a control character, an unpaired surrogate or, on Windows, a name a
 * device owns, so its [toString] can be handed to `java.nio.file.Path.of`, to `node:fs` or to any other API of the
 * operating system as it is. On the JVM, `toNioPath()` and `toHostPath()` convert between a host path and a
 * `java.nio.file.Path`.
 *
 * Comparing two host paths compares their text exactly, letter case included, also on Windows: two paths that differ
 * only in case are different values, so a check such as [startsWith] never accepts more than it should.
 *
 * A host path only names a location; creating one never reads or writes the disk. It is immutable and safe to share
 * between threads, and exists on every target. [toFilePath] turns it into a [FilePath] of `katalog-files`.
 *
 * @since 1.0.0
 */
public class HostPath internal constructor(internal val path: FilePath) : Comparable<HostPath> {
    /**
     * The style of the operating system the path belongs to.
     *
     * @since 1.0.0
     */
    public val style: PathStyle get() = path.style

    /**
     * The names below the root, outermost first; empty for the root itself.
     *
     * @since 1.0.0
     */
    public val names: List<String> get() = path.names

    private val text: String = path.toString()

    /**
     * The last name of the path, or `null` for a root.
     *
     * @since 1.0.0
     */
    public val name: String? get() = path.name

    /**
     * The path one level up, or `null` for a root.
     *
     * @since 1.0.0
     */
    public val parent: HostPath? get() = path.parent?.let(::HostPath)

    /**
     * The root of the path as the operating system writes it, such as `/`, `C:\` or `\\server\share\`.
     *
     * @since 1.0.0
     */
    public val rootText: String get() = text.removeSuffix(names.joinToString(separator = style.separator.toString()))

    /**
     * Returns the path of [children] below this path, each a single name.
     *
     * @param children the names to append, outermost first.
     * @return the path below this one.
     * @throws IllegalArgumentException if a child is empty, `.`, `..`, contains a separator or breaks a rule of
     * [style], or if the result would be longer than [DirectoriesLimits.MAX_PATH_LENGTH].
     * @since 1.0.0
     */
    public fun resolve(vararg children: String): HostPath {
        children.forEach { child -> requireName(child) }
        return requireNotNull(resolveOrNull(children.asList())) {
            "The resolved path would be longer than ${DirectoriesLimits.MAX_PATH_LENGTH} characters"
        }
    }

    internal fun resolveOrNull(children: List<String>): HostPath? {
        val isValid = children.all { child -> HostPathGrammar.problemOfName(child, style) == null }
        val joined = children.joinToString(separator = style.separator.toString())
        val gap = minOf(a = names.size, b = children.size, c = 1)
        val isShort = text.length + gap + joined.length <= DirectoriesLimits.MAX_PATH_LENGTH
        val isAcceptable = isValid && isShort
        if (!isAcceptable) return null
        return HostPath(path.resolve(FilePath.parse(joined, style)))
    }

    /**
     * Tells whether this path is [other] or lies below it, comparing root and names exactly.
     *
     * @param other the path that may contain this one.
     * @return `true` if this path equals [other] or lies below it.
     * @since 1.0.0
     */
    public fun startsWith(other: HostPath): Boolean = path.startsWith(other.path)

    /**
     * Returns the names that lead from [base] to this path, or `null` if this path does not lie below [base].
     *
     * @param base the path to start from.
     * @return the names below [base], empty for [base] itself.
     * @since 1.0.0
     */
    public fun relativeTo(base: HostPath): List<String>? {
        if (!startsWith(base)) return null
        return names.drop(base.names.size).immutableList()
    }

    /**
     * Returns the text of the path in the form the long-path APIs of Windows take, `\\?\C:\…` or
     * `\\?\UNC\server\share\…`, which no API normalises again; for [PathStyle.Posix] it is the same as [toString].
     *
     * @return the extended text of the path.
     * @since 1.0.0
     */
    public fun toExtendedText(): String {
        val isShare = text.startsWith(SHARE_PREFIX)
        return when (style) {
            PathStyle.Posix -> text
            PathStyle.Windows -> extendedWindowsText(isShare)
        }
    }

    /**
     * Returns this host path as a [FilePath], to be used with the files of `katalog-files`.
     *
     * @return the same location as a file path.
     * @since 2.0.0
     */
    public fun toFilePath(): FilePath = path

    override fun compareTo(other: HostPath): Int = text.compareTo(other.text)

    override fun equals(other: Any?): Boolean = other is HostPath && style == other.style && text == other.text

    override fun hashCode(): Int = 31 * style.hashCode() + text.hashCode()

    /**
     * Returns the native text of the path, such as `/home/ada/.config/app` or `C:\Users\Ada\AppData\Roaming\app`.
     *
     * @return the text of the path.
     * @since 1.0.0
     */
    override fun toString(): String = text

    private fun extendedWindowsText(isShare: Boolean): String = when (isShare) {
        true -> EXTENDED_SHARE_PREFIX + text.removePrefix(SHARE_PREFIX)
        false -> EXTENDED_PREFIX + text
    }

    private fun requireName(child: String) {
        val problem = HostPathGrammar.problemOfName(child, style)
        problem?.let { found -> throw IllegalArgumentException("${SafeText.quoted(child)} is no single name: $found") }
    }

    /**
     * Parses texts into host paths.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Parses [text] as an absolute path of [style].
         *
         * @param text the path as the operating system writes it.
         * @param style the style the path is written in; the style of the running program by default.
         * @return the normalised path.
         * @throws IllegalArgumentException if [text] is no absolute path of [style]; the message names the
         * [HostPathProblem] and shows the text escaped and shortened.
         * @since 1.0.0
         */
        public fun parse(text: String, style: PathStyle = PathStyle.current): HostPath =
            when (val parsed = HostPathGrammar.parse(text, style)) {
                is ParsedHostPath.Valid -> {
                    parsed.path
                }

                is ParsedHostPath.Invalid -> {
                    throw IllegalArgumentException("${SafeText.quoted(text)} is no host path: ${parsed.problem}")
                }
            }

        /**
         * Parses [text] as an absolute path of [style], or returns `null` if it is none.
         *
         * @param text the path as the operating system writes it.
         * @param style the style the path is written in; the style of the running program by default.
         * @return the normalised path, or `null`.
         * @since 1.0.0
         */
        public fun parseOrNull(text: String, style: PathStyle = PathStyle.current): HostPath? {
            val parsed = HostPathGrammar.parse(text, style)
            return (parsed as? ParsedHostPath.Valid)?.path
        }

        /**
         * Returns why [text] is no absolute path of [style], or `null` if it is one.
         *
         * @param text the path as the operating system writes it.
         * @param style the style the path is written in.
         * @return the problem, or `null`.
         * @since 1.0.0
         */
        public fun problemOf(text: String, style: PathStyle = PathStyle.current): HostPathProblem? {
            val parsed = HostPathGrammar.parse(text, style)
            return (parsed as? ParsedHostPath.Invalid)?.problem
        }

        /**
         * Returns why [name] is no single name of a path of [style], or `null` if it is one.
         *
         * A name is refused when it is empty, `.` or `..`, holds a separator, a control character or an unpaired
         * surrogate, or is longer than [DirectoriesLimits.MAX_NAME_LENGTH]; on Windows also when it holds one of
         * `< > : " | ? *`, ends with a dot or a space or is reserved for a device, such as `CON`, `NUL.txt`, `COM1`,
         * `LPT²`, `CONIN$` or `CLOCK$`, in any letter case.
         *
         * @param name the name to check.
         * @param style the style whose rules apply.
         * @return the problem, or `null`.
         * @since 1.0.0
         */
        public fun problemOfName(name: String, style: PathStyle = PathStyle.current): HostPathProblem? =
            HostPathGrammar.problemOfName(name, style)
    }
}
