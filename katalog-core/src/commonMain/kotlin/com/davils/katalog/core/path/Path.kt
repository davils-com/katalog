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

import com.davils.katalog.core.internal.grammar.FileRoots
import com.davils.katalog.core.internal.grammar.Parsed
import com.davils.katalog.core.internal.grammar.PathGrammar
import com.davils.katalog.core.internal.grammar.Segments
import com.davils.katalog.core.internal.grammar.problemOrNull
import com.davils.katalog.core.internal.grammar.valueOrNull
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.directories.HostPath
import com.davils.katalog.files.PathStyle
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

private const val DOT: Char = '.'
private const val WINDOWS_SEPARATOR: String = """\"""

/**
 * A location in a file system of Katalog: the [scheme] of a mount and the [layers] of names below its root, written as
 * `memory://docs/readme.md`.
 *
 * The scheme is written in lower case: [parse] lowers the ASCII letters `A` to `Z` of it and refuses every other
 * character that [Scheme] does not allow, so `MEMORY://a` is `memory://a`.
 *
 * Every layer after the first lies in an archive that the layer before names: `data://bundle.zip!/docs/readme.md`
 * is `docs/readme.md` inside the archive `bundle.zip` of the mount `data`, and `data://bundle.zip!/` is the root of
 * that archive. A path has at most [FileSystemLimits.MAX_LAYERS] layers, at most [FileSystemLimits.MAX_DEPTH] names
 * and a text of at most [FileSystemLimits.MAX_PATH_LENGTH] characters, and every name follows the rules of a
 * [RelativePath], so a path never climbs out of its mount or its archive.
 *
 * Paths of the scheme [Scheme.FILE] name places of the operating system and keep their root: `file:///home/ada`
 * on a POSIX system, `file:///C:/Users/Ada` for a drive, whose letter is always upper case, and
 * `file:////server/share/folder` for a share, as RFC 8089 writes them. The root of a drive or a share is the first
 * name of the first layer, a `..` never climbs above it, and [file] and [toHostPath] convert between such a path and a
 * [HostPath]. A POSIX path whose first name would read as a drive or a share, such as `/C:`, cannot be written under
 * `file:` and is refused with [PathProblem.InvalidRoot].
 *
 * A path is immutable, safe to share between threads and exists on the JVM, on Wasm and on Kotlin/Native.
 *
 * @since 1.0.0
 */
public class Path private constructor(
    /**
     * The scheme of the mount the path lies in.
     *
     * @since 1.0.0
     */
    public val scheme: Scheme,
    layers: List<RelativePath>,
) : Comparable<Path> {
    /**
     * The layers of the path: the path below the root of the mount first, then one path per archive it lies in.
     *
     * @since 1.0.0
     */
    public val layers: List<RelativePath> = layers.immutableList()

    private val rootDepth: Int = 1.takeIf { isFileRooted(scheme, layers[0].segments.firstOrNull()) } ?: 0

    private val layerRootDepth: Int get() = rootDepth.takeIf { layers.size == 1 } ?: 0

    private val text: String = PathGrammar.render(scheme, layers.map { layer -> layer.segments })

    /**
     * The path in the innermost layer, below the root of the mount or of the innermost archive.
     *
     * @since 1.0.0
     */
    public val innermost: RelativePath get() = layers.last()

    /**
     * The path below the root of the mount, the first layer.
     *
     * @since 1.0.0
     */
    public val outer: RelativePath get() = layers.first()

    /**
     * Whether the path is the root of its mount or, for `file:`, the root of a drive or a share.
     *
     * @since 1.0.0
     */
    public val isRoot: Boolean get() = layers.size == 1 && outer.depth == rootDepth

    /**
     * Whether the path lies inside an archive.
     *
     * @since 1.0.0
     */
    public val isArchiveEntry: Boolean get() = layers.size > 1

    /**
     * How many archives the path lies in.
     *
     * @since 1.0.0
     */
    public val archiveNesting: Int get() = layers.size - 1

    /**
     * The path of the innermost archive the path lies in, or `null` if it lies in none.
     *
     * @since 1.0.0
     */
    public val archiveHost: Path?
        get() {
            if (!isArchiveEntry) return null
            return Path(scheme, layers.dropLast(1))
        }

    /**
     * The last name of the path, or `null` for a root.
     *
     * @since 1.0.0
     */
    public val name: String? get() = innermost.name.takeUnless { isRoot }

    /**
     * The text after the last dot of [name], or `null` if the name has no dot after its first character.
     *
     * @since 1.0.0
     */
    public val extension: String?
        get() {
            val found = name ?: return null
            val dot = found.lastIndexOf(DOT)
            return found.substring(dot + 1).takeIf { dot > 0 && dot < found.lastIndex }
        }

    /**
     * The [name] without its [extension] and the dot before it, or `null` for a root.
     *
     * @since 1.0.0
     */
    public val nameWithoutExtension: String?
        get() {
            val found = name ?: return null
            val suffix = extension?.let { known -> DOT + known }.orEmpty()
            return found.removeSuffix(suffix)
        }

    /**
     * The path one level up: the parent in the innermost layer, the archive itself for the root of an archive, or
     * `null` for a root.
     *
     * @since 1.0.0
     */
    public val parent: Path?
        get() {
            if (innermost.depth == layerRootDepth) return archiveHost
            return Path(scheme, layers.dropLast(1) + RelativePath.trusted(innermost.segments.dropLast(1)))
        }

    /**
     * The number of names of the path over all its layers.
     *
     * @since 1.0.0
     */
    public val depth: Int get() = layers.sumOf { layer -> layer.depth }

    /**
     * The names of the path over all its layers, outermost first.
     *
     * @since 1.0.0
     */
    public val segments: List<String> get() = layers.flatMap { layer -> layer.segments }.immutableList()

    /**
     * Returns the path of [text] read relative to this path in its innermost layer; `..` may climb up to the root of
     * the layer, of the drive or of the share, but not above it.
     *
     * @param text the relative text, such as `../other.md`.
     * @return the resolved path.
     * @throws IllegalArgumentException if the result breaks a rule of a path; the message names the [PathProblem]
     * and shows the text escaped and shortened.
     * @since 1.0.0
     */
    public fun resolve(text: String): Path {
        val resolved = resolveOrNull(text)
        return requireNotNull(resolved) { "${SafeText.quoted(text)} cannot be resolved against the path" }
    }

    /**
     * Returns the path of [text] read relative to this path in its innermost layer, or `null` if the result breaks
     * a rule of a path.
     *
     * @param text the relative text.
     * @return the resolved path, or `null`.
     * @since 1.0.0
     */
    public fun resolveOrNull(text: String): Path? {
        val root = innermost.segments.take(layerRootDepth)
        val below = innermost.segments.drop(root.size)
        val segments = Segments.normalise(text, below).valueOrNull() ?: return null
        return validOrNull(scheme, layers.dropLast(1).map { layer -> layer.segments } + listOf(root + segments))
    }

    /**
     * Returns the path of [relative] below this path in its innermost layer.
     *
     * @param relative the path to append.
     * @return the joined path.
     * @throws IllegalArgumentException if the joined path is too deep.
     * @since 1.0.0
     */
    public fun resolve(relative: RelativePath): Path = resolve(relative.toString())

    /**
     * Returns the path of the single name [name] below this path.
     *
     * @param name the name of the child.
     * @return the path of the child.
     * @throws IllegalArgumentException if [name] is no single name or the path would break a limit.
     * @since 1.0.0
     */
    public fun child(name: String): Path = Path(scheme, layers.dropLast(1) + innermost.child(name)).checked()

    /**
     * Returns the path of [name] next to this path, or `null` for a root.
     *
     * @param name the name of the sibling.
     * @return the path of the sibling, or `null`.
     * @throws IllegalArgumentException if [name] is no single name.
     * @since 1.0.0
     */
    public fun sibling(name: String): Path? = parent?.child(name)

    /**
     * Returns the root of the archive this path names, such as `data://bundle.zip!/` for `data://bundle.zip`.
     *
     * @return the root of the archive.
     * @throws IllegalArgumentException if the path is a root or would have more than [FileSystemLimits.MAX_LAYERS]
     * layers.
     * @since 1.0.0
     */
    public fun archiveRoot(): Path {
        require(!isRoot && !innermost.isEmpty) { "A root names no archive" }
        return Path(scheme, layers + RelativePath.EMPTY).checked()
    }

    /**
     * Tells whether this path is [base] or lies below it, in the same mount and the same archives.
     *
     * @param base the path that may contain this one.
     * @return `true` if this path starts with [base].
     * @since 1.0.0
     */
    public fun startsWith(base: Path): Boolean {
        if (scheme != base.scheme || layers.size < base.layers.size) return false
        val last = base.layers.lastIndex
        val isSameOuter = layers.subList(
            fromIndex = 0,
            toIndex = last,
        ) == base.layers.subList(fromIndex = 0, toIndex = last)
        return isSameOuter && layers[last].startsWith(base.layers[last])
    }

    /**
     * Returns the names that lead from [base] to this path within the innermost layer, or `null` if this path does
     * not lie below [base] in the same layer.
     *
     * @param base the path to start from.
     * @return the path below [base].
     * @since 1.0.0
     */
    public fun relativeTo(base: Path): RelativePath? {
        if (layers.size != base.layers.size || !startsWith(base)) return null
        return innermost.relativeTo(base.innermost)
    }

    /**
     * Returns the [HostPath] this `file:` path names, or `null` if it is no `file:` path, lies in an archive or is no
     * valid path of the operating system its root belongs to.
     *
     * A path whose first name is a drive or a share converts to a Windows path, every other one to a POSIX path.
     *
     * @return the host path, or `null`.
     * @since 1.0.0
     */
    public fun toHostPath(): HostPath? {
        if (scheme != Scheme.FILE || isArchiveEntry) return null
        val first = outer.segments.firstOrNull()
        val below = outer.segments.drop(rootDepth)
        val isWindows = rootDepth == 1
        val hostText = when (isWindows) {
            true -> first + WINDOWS_SEPARATOR + below.joinToString(WINDOWS_SEPARATOR)
            false -> "/" + below.joinToString("/")
        }
        val style = PathStyle.Windows.takeIf { isWindows } ?: PathStyle.Posix
        return HostPath.parseOrNull(hostText, style)
    }

    override fun compareTo(other: Path): Int {
        val byScheme = scheme.compareTo(other.scheme)
        if (byScheme != 0) return byScheme
        val shared = minOf(a = layers.size, b = other.layers.size)
        val order = (0 until shared).firstNotNullOfOrNull { index ->
            layers[index].compareTo(other.layers[index]).takeIf { found -> found != 0 }
        }
        return order ?: layers.size.compareTo(other.layers.size)
    }

    override fun equals(other: Any?): Boolean = other is Path && text == other.text

    override fun hashCode(): Int = text.hashCode()

    /**
     * Returns the text of the path, such as `memory://docs/readme.md` or `file:///C:/Users/Ada`, which [parse] reads
     * back into an equal path.
     *
     * The text holds the names as they are; a message that shows it writes it through `SafeText`.
     *
     * @return the text of the path.
     * @since 1.0.0
     */
    override fun toString(): String = text

    private fun checked(): Path {
        val problem = PathGrammar.depthProblem(layers.map { layer -> layer.segments })
            ?: PathProblem.TooLong.takeIf { text.length > FileSystemLimits.MAX_PATH_LENGTH }
        problem?.let { found -> throw IllegalArgumentException("The path would break a limit: ${found.name}") }
        return this
    }

    /**
     * Parses and creates paths.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Parses [text] as a path, such as `memory://docs/readme.md`.
         *
         * @param text the text of the path.
         * @return the normalised path, its scheme in lower case.
         * @throws IllegalArgumentException if [text] is no path; the message names the [PathProblem] and shows the
         * text escaped and shortened.
         * @since 1.0.0
         */
        public fun parse(text: String): Path = when (val parsed = PathGrammar.parse(text)) {
            is Parsed.Valid -> {
                Path(parsed.value.scheme, parsed.value.layers.map(RelativePath::trusted))
            }

            is Parsed.Invalid -> {
                throw IllegalArgumentException(
                    "${SafeText.quoted(text)} is no path: ${parsed.problem}",
                )
            }
        }

        /**
         * Parses [text] as a path, or returns `null` if it is none.
         *
         * @param text the text of the path.
         * @return the normalised path, its scheme in lower case, or `null`.
         * @since 1.0.0
         */
        public fun parseOrNull(text: String): Path? {
            val [scheme, layers] = PathGrammar.parse(text).valueOrNull() ?: return null
            return Path(scheme, layers.map(RelativePath::trusted))
        }

        /**
         * Returns why [text] is no path, or `null` if it is one.
         *
         * @param text the text of the path.
         * @return the problem, or `null`.
         * @since 1.0.0
         */
        public fun problemOf(text: String): PathProblem? = PathGrammar.parse(text).problemOrNull()

        /**
         * Returns the path of [relative] below the root of the mount [scheme].
         *
         * @param scheme the scheme of the mount.
         * @param relative the path below its root.
         * @return the path.
         * @throws IllegalArgumentException if a `file:` path starts with a name that would read as a drive or a share
         * but is none, or the path is too long.
         * @since 1.0.0
         */
        public fun of(scheme: Scheme, relative: RelativePath): Path {
            val path = validOrNull(scheme, listOf(relative.segments))
            return requireNotNull(path) { "The names are no path of the scheme $scheme" }
        }

        /**
         * Returns the root of the mount [scheme].
         *
         * @param scheme the scheme of the mount.
         * @return the root.
         * @since 1.0.0
         */
        public fun root(scheme: Scheme): Path = Path(scheme, listOf(RelativePath.EMPTY))

        /**
         * Returns the `file:` path of [host].
         *
         * @param host the path of the operating system.
         * @return the path, such as `file:///C:/Users/Ada` for `C:\Users\Ada`.
         * @throws IllegalArgumentException if [host] is a POSIX path whose first name reads as a drive or a share,
         * or holds a name a path of Katalog refuses, such as one ending with `!`.
         * @since 1.0.0
         */
        public fun file(host: HostPath): Path {
            val path = fileOrNull(host)
            return requireNotNull(path) { "The host path cannot be written as a path of the scheme file" }
        }

        /**
         * Returns the `file:` path of [host], or `null` if it cannot be written as one.
         *
         * @param host the path of the operating system.
         * @return the path, or `null`.
         * @since 1.0.0
         */
        public fun fileOrNull(host: HostPath): Path? {
            val isWindows = host.style == PathStyle.Windows
            val roots = listOf(host.rootText.removeSuffix(WINDOWS_SEPARATOR)).takeIf { isWindows }
            val isAmbiguous = !isWindows && FileRoots.looksLikeRoot(host.names.firstOrNull())
            return validOrNull(Scheme.FILE, listOf(roots.orEmpty() + host.names)).takeUnless { isAmbiguous }
        }

        internal fun trusted(scheme: Scheme, layers: List<List<String>>): Path =
            Path(scheme, layers.map(RelativePath::trusted))

        private fun isFileRooted(scheme: Scheme, first: String?): Boolean =
            scheme == Scheme.FILE && FileRoots.isRoot(first)

        private fun validOrNull(scheme: Scheme, layers: List<List<String>>): Path? {
            val first = layers[0].firstOrNull()
            val isFile = scheme == Scheme.FILE
            val hasRoot = isFile && FileRoots.isRoot(first)
            val rootProblem = PathProblem.InvalidRoot.takeIf { isFile && !hasRoot && FileRoots.looksLikeRoot(first) }
            val names = layers.mapIndexed { index, layer -> layer.drop(1.takeIf { index == 0 && hasRoot } ?: 0) }
            val problem = rootProblem
                ?: names.firstNotNullOfOrNull { layer -> Segments.validated(layer) }
                ?: PathGrammar.depthProblem(layers)
            if (problem != null) return null
            val path = Path(scheme, layers.map(RelativePath::trusted))
            return path.takeIf { path.text.length <= FileSystemLimits.MAX_PATH_LENGTH }
        }
    }
}
