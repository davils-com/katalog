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

import com.davils.katalog.files.internal.path.PathAlgebra
import com.davils.katalog.files.internal.path.PathGrammar
import com.davils.katalog.files.internal.path.PathNames
import com.davils.katalog.files.internal.path.PathOutcome
import com.davils.katalog.files.internal.path.PathRoot
import com.davils.katalog.files.internal.path.PathUris
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

private const val EXTENSION_DOT: String = "."

/**
 * A path of the operating system, absolute or relative, written in the [style] of that system: the multiplatform
 * counterpart of `java.nio.file.Path`.
 *
 * A file path consists of an optional root and a list of [names]. The roots of [PathStyle.Posix] are `/`; the roots of
 * [PathStyle.Windows] are a drive such as `C:\`, a share such as `\\server\share\`, a drive without a directory
 * such as `C:`, which is relative to the current directory of that drive, and a lone `\`, which is relative to the
 * current drive. A long Windows path such as `\\?\C:\…` or `\\?\UNC\server\share\…` is read as the same path
 * without the prefix; the device namespace, `\\.\` and `\??\`, is refused.
 *
 * Parsing collapses repeated separators, drops a trailing separator, reads `/` as `\` on Windows and writes a drive
 * letter in upper case, but it keeps `.` and `..`; [normalized] removes them. A name never holds NUL or an unpaired
 * surrogate and is at most [FileLimits.MAX_NAME_LENGTH] long; on Windows it also never holds a control character or
 * one of `< > : " | ? *`, never ends with a dot or a space and is never the name of a device, such as `CON`, `NUL.txt`
 * or `COM1`, because Windows would read such a name as another file or a device. A POSIX name may hold any other
 * character, a line break included, because the disk may hold such a name: [toString] returns the text as it is, to be
 * handed to the operating system, so a message that shows a path escapes it first.
 *
 * Unlike `java.nio.file.Path` on Windows, two paths compare by their exact text, letter case included, on every style:
 * a check such as [startsWith] never accepts more than it should, even in a directory that distinguishes case.
 *
 * A file path only names a location; creating or changing one never reads or writes the disk. It is immutable, safe
 * to share between threads and exists on every target, Wasm included.
 *
 * @since 2.0.0
 */
public class FilePath internal constructor(
    /**
     * The style of the operating system the path belongs to.
     *
     * @since 2.0.0
     */
    public val style: PathStyle,
    internal val root: PathRoot?,
    names: List<String>,
) : Comparable<FilePath> {
    /**
     * The names below the root, outermost first; empty for a root and for the empty path.
     *
     * @since 2.0.0
     */
    public val names: List<String> = names.immutableList()

    private val text: String = root?.text.orEmpty() + names.joinToString(separator = style.separator.toString())

    /**
     * Whether the path is absolute: it starts with `/`, a drive such as `C:\` or a share.
     *
     * @since 2.0.0
     */
    public val isAbsolute: Boolean get() = root?.isAbsolute == true

    /**
     * Whether the path has neither a root nor a name, as the text `""` parses.
     *
     * @since 2.0.0
     */
    public val isEmpty: Boolean get() = root == null && names.isEmpty()

    /**
     * The number of [names].
     *
     * @since 2.0.0
     */
    public val nameCount: Int get() = names.size

    /**
     * The root of the path alone, such as `/`, `C:\`, `\\server\share\`, `C:` or `\`, or `null` for a path
     * without a root.
     *
     * @since 2.0.0
     */
    public val rootPath: FilePath? get() = root?.let { found ->
        FilePath(
            style = style,
            root = found,
            names = emptyList(),
        )
    }

    /**
     * The last name of the path, or `null` for a root and for the empty path.
     *
     * @since 2.0.0
     */
    public val name: String? get() = names.lastOrNull()

    /**
     * The last name of the path as a relative path, or `null` for a root and for the empty path.
     *
     * @since 2.0.0
     */
    public val fileName: FilePath? get() = name?.let { last ->
        FilePath(
            style = style,
            root = null,
            names = listOf(last),
        )
    }

    /**
     * The last name without its extension, such as `config` for `config.yaml` and `archive.tar` for
     * `archive.tar.gz`; a name that starts with its only dot, such as `.bashrc`, has no extension. Empty for a root
     * and for the empty path.
     *
     * @since 2.0.0
     */
    public val stem: String get() = PathNames.stemOf(name.orEmpty())

    /**
     * The extension of the last name without its dot, such as `yaml` for `config.yaml`, or the empty text when the
     * name has none.
     *
     * @since 2.0.0
     */
    public val extension: String
        get() {
            val withDot = name.orEmpty().removePrefix(stem)
            return withDot.removePrefix(EXTENSION_DOT)
        }

    /**
     * The path one name up: `null` for a root, for the empty path and for a single relative name, whose parent is
     * unknown without the current directory.
     *
     * @since 2.0.0
     */
    public val parent: FilePath?
        get() {
            val isRootedName = names.isNotEmpty() && root != null
            val hasParent = names.size > 1 || isRootedName
            return FilePath(style = style, root = root, names = names.dropLast(1)).takeIf { hasParent }
        }

    /**
     * Returns the name at [index] as a relative path.
     *
     * @param index the position of the name, `0` for the outermost.
     * @return the name as a relative path of one name.
     * @throws IllegalArgumentException if [index] is not a position of [names].
     * @since 2.0.0
     */
    public fun name(index: Int): FilePath {
        require(index in names.indices) { "The path has no name at $index" }
        return FilePath(style = style, root = null, names = listOf(names[index]))
    }

    /**
     * Returns the names from [beginIndex] up to [endIndex], exclusive, as a relative path.
     *
     * @param beginIndex the position of the first name.
     * @param endIndex the position after the last name.
     * @return the relative path of those names.
     * @throws IllegalArgumentException if the range is empty or lies outside [names].
     * @since 2.0.0
     */
    public fun subpath(beginIndex: Int, endIndex: Int): FilePath {
        val isRange = beginIndex in 0..<endIndex && endIndex <= names.size
        require(isRange) { "The path has no names from $beginIndex to $endIndex" }
        return FilePath(style = style, root = null, names = names.subList(fromIndex = beginIndex, toIndex = endIndex))
    }

    /**
     * Tells whether this path starts with [other]: the same root and the same first names, compared exactly.
     *
     * @param other the path that may begin this one.
     * @return `true` if this path is [other] or lies below it.
     * @since 2.0.0
     */
    public fun startsWith(other: FilePath): Boolean {
        val isSameRoot = style == other.style && root == other.root
        val isLonger = names.size >= other.names.size
        return isSameRoot && isLonger && names.subList(fromIndex = 0, toIndex = other.names.size) == other.names
    }

    /**
     * Tells whether this path starts with the path [other] parses to in the same style.
     *
     * @param other the text of the path that may begin this one.
     * @return `true` if this path starts with it.
     * @throws IllegalArgumentException if [other] is no path of [style].
     * @since 2.0.0
     */
    public fun startsWith(other: String): Boolean = startsWith(parse(other, style))

    /**
     * Tells whether this path ends with [other]: an absolute or rooted [other] must equal this path, a relative one
     * must equal its last names; the empty path ends only the empty path.
     *
     * @param other the path that may end this one.
     * @return `true` if this path ends with [other].
     * @since 2.0.0
     */
    public fun endsWith(other: FilePath): Boolean {
        if (other.root != null || other.isEmpty) return this == other
        val isLonger = style == other.style && names.size >= other.names.size
        return isLonger && names.subList(fromIndex = names.size - other.names.size, toIndex = names.size) == other.names
    }

    /**
     * Tells whether this path ends with the path [other] parses to in the same style.
     *
     * @param other the text of the path that may end this one.
     * @return `true` if this path ends with it.
     * @throws IllegalArgumentException if [other] is no path of [style].
     * @since 2.0.0
     */
    public fun endsWith(other: String): Boolean = endsWith(parse(other, style))

    /**
     * Returns the path without `.` names and with every `..` taken back together with the name before it, without
     * reading the disk.
     *
     * A `..` directly below a root is dropped, since nothing lies above a root; a relative path, and a Windows path
     * relative to the current directory of a drive such as `C:..\x`, keeps its leading `..` names. Because links are
     * not followed, the result may name another file than this path when a name before a `..` is a link.
     *
     * @return the normalised path.
     * @since 2.0.0
     */
    public fun normalized(): FilePath {
        val normalized = PathAlgebra.normalized(names, canClimb = PathAlgebra.canClimb(root))
        return FilePath(style = style, root = root, names = normalized)
    }

    /**
     * Returns [other] resolved against this path.
     *
     * An absolute [other] is returned as it is, and the empty path returns this path. A relative [other] is appended
     * to this path. On Windows a path rooted at `\` takes the drive or the share of this path, and a path such as
     * `C:x` is appended when this path lies on the same drive and returned as it is otherwise.
     *
     * @param other the path to resolve.
     * @return the resolved path.
     * @throws IllegalArgumentException if [other] has another style or the result would be longer than
     * [FileLimits.MAX_PATH_LENGTH].
     * @since 2.0.0
     */
    public fun resolve(other: FilePath): FilePath {
        require(
            other.style == style,
        ) { "A path of style ${other.style} cannot be resolved against one of style $style" }
        val resolved = resolvedOf(other)
        require(resolved.text.length <= FileLimits.MAX_PATH_LENGTH) {
            "The resolved path would be longer than ${FileLimits.MAX_PATH_LENGTH} characters"
        }
        return resolved
    }

    /**
     * Returns the path [other] parses to in the same style, resolved against this path.
     *
     * @param other the text of the path to resolve.
     * @return the resolved path.
     * @throws IllegalArgumentException if [other] is no path of [style] or the result would be too long.
     * @since 2.0.0
     */
    public fun resolve(other: String): FilePath = resolve(parse(other, style))

    /**
     * Returns [other] resolved against the [parent] of this path, or [other] itself when this path has no parent.
     *
     * @param other the path to resolve.
     * @return the sibling path.
     * @throws IllegalArgumentException if [other] has another style or the result would be too long.
     * @since 2.0.0
     */
    public fun resolveSibling(other: FilePath): FilePath {
        require(
            other.style == style,
        ) { "A path of style ${other.style} cannot be resolved against one of style $style" }
        val base = parent ?: return other
        return base.resolve(other)
    }

    /**
     * Returns the relative path that leads from [base] to this path, so that `base.resolve(relativeTo(base))` names
     * the same location as this path, such as `app/config.yaml` for `/etc/app/config.yaml` relative to `/etc`.
     *
     * Both paths are normalised first. They must have the same root, or none; [base] must not climb out with `..`
     * where this path does not, since the name to climb back into is unknown without the disk.
     *
     * @param base the path to start from.
     * @return the relative path from [base] to this path, empty when both are the same.
     * @throws IllegalArgumentException if the styles or the roots differ or the way cannot be written without the
     * disk.
     * @since 2.0.0
     */
    public fun relativeTo(base: FilePath): FilePath {
        require(base.style == style && base.root == root) { "Only paths of the same style and root relativize" }
        val relative = PathAlgebra.relativeNames(from = base.normalized().names, to = normalized().names)
        requireNotNull(relative) { "The way from the base to this path climbs above a name that is unknown" }
        val result = FilePath(style = style, root = null, names = relative)
        require(result.text.length <= FileLimits.MAX_PATH_LENGTH) {
            "The relative path would be longer than ${FileLimits.MAX_PATH_LENGTH} characters"
        }
        return result
    }

    /**
     * Returns this path with the extension of its last name replaced by [extension], such as `config.bak` for
     * `config.yaml` and `withExtension("bak")`; the empty extension removes it, and a name without one gains it.
     *
     * @param extension the new extension, without its dot.
     * @return the path with the new extension.
     * @throws IllegalArgumentException if the path has no name, or the new name is no name of [style], such as one
     * with a separator.
     * @since 2.0.0
     */
    public fun withExtension(extension: String): FilePath {
        val current = requireNotNull(name) { "Only a path with a name has an extension" }
        val suffix = (EXTENSION_DOT + extension).takeIf { extension.isNotEmpty() }.orEmpty()
        val renamed = PathNames.stemOf(current) + suffix
        require(PathNames.problemOf(renamed, style) == null) { "The extension makes the name invalid" }
        return FilePath(style = style, root = root, names = names.dropLast(1) + renamed)
    }

    /**
     * Returns [other] resolved against this path, as [resolve] does: `disk.home / ".config" / "app"`.
     *
     * @param other the text of the path to resolve.
     * @return the resolved path.
     * @throws IllegalArgumentException if [other] is no path of [style] or the result would be too long.
     * @since 2.0.0
     */
    public operator fun div(other: String): FilePath = resolve(other)

    /**
     * Returns [other] resolved against this path, as [resolve] does.
     *
     * @param other the path to resolve.
     * @return the resolved path.
     * @throws IllegalArgumentException if [other] has another style or the result would be too long.
     * @since 2.0.0
     */
    public operator fun div(other: FilePath): FilePath = resolve(other)

    /**
     * Returns whether the names of this path match [glob], such as `config matches glob("*.yaml")` for a relative
     * `config.yaml`; the root is ignored.
     *
     * @param glob the pattern.
     * @return `true` if the pattern matches.
     * @since 2.0.0
     */
    public infix fun matches(glob: Glob): Boolean = glob.matches(this)

    /**
     * Returns the `file:` URI of this absolute path, as RFC 8089 writes it: `file:///home/ada/a.txt`,
     * `file:///C:/Users/Ada/a.txt` or `file://server/share/a.txt`.
     *
     * Every byte of the UTF-8 form of a name except the letters, the digits and `- . _ ~` is escaped, and the names
     * `.` and `..` are escaped completely, so that no reader of the URI removes them; [fromUri] reads the URI back to
     * this path.
     *
     * @return the URI of the path.
     * @throws IllegalStateException if the path is not absolute.
     * @since 2.0.0
     */
    public fun toUri(): String = checkNotNull(PathUris.uriOrNull(this)) { "Only an absolute path has a file URI" }

    override fun compareTo(other: FilePath): Int {
        val styles = style.compareTo(other.style)
        return styles.takeIf { difference -> difference != 0 } ?: text.compareTo(other.text)
    }

    override fun equals(other: Any?): Boolean = other is FilePath && style == other.style && text == other.text

    override fun hashCode(): Int = 31 * style.hashCode() + text.hashCode()

    /**
     * Returns the text of the path as the operating system writes it, such as `/home/ada/a.txt`, `C:\Users\Ada` or
     * `docs/a.txt`, unescaped.
     *
     * @return the text of the path.
     * @since 2.0.0
     */
    override fun toString(): String = text

    private fun resolvedOf(other: FilePath): FilePath = when (val otherRoot = other.root) {
        null -> {
            FilePath(style = style, root = root, names = names + other.names)
        }

        PathRoot.Backslash -> {
            FilePath(
                style = style,
                root = PathAlgebra.anchoredRoot(root) ?: otherRoot,
                names = other.names,
            )
        }

        is PathRoot.DriveRelative -> {
            sameDriveOf(other, otherRoot.letter)
        }

        PathRoot.Slash, is PathRoot.Drive, is PathRoot.Share -> {
            other
        }
    }

    private fun sameDriveOf(other: FilePath, letter: Char): FilePath {
        val isSameDrive = PathAlgebra.driveOf(root) == letter
        return FilePath(style = style, root = root, names = names + other.names).takeIf { isSameDrive } ?: other
    }

    /**
     * Parses texts and `file:` URIs into file paths.
     *
     * @since 2.0.0
     */
    public companion object {
        /**
         * Parses [text] as a path of [style].
         *
         * @param text the path as the operating system writes it; `""` is the empty path.
         * @param style the style the path is written in; the style of the running program by default.
         * @return the parsed path.
         * @throws IllegalArgumentException if [text] is no path of [style]; the message names the [FilePathProblem]
         * and shows the text escaped and shortened.
         * @since 2.0.0
         */
        public fun parse(text: String, style: PathStyle = PathStyle.current): FilePath =
            pathOf(PathGrammar.parse(text, style)) { problem -> "${SafeText.quoted(text)} is no file path: $problem" }

        /**
         * Parses [text] as a path of [style], or returns `null` if it is none.
         *
         * @param text the path as the operating system writes it.
         * @param style the style the path is written in; the style of the running program by default.
         * @return the parsed path, or `null`.
         * @since 2.0.0
         */
        public fun parseOrNull(text: String, style: PathStyle = PathStyle.current): FilePath? =
            (PathGrammar.parse(text, style) as? PathOutcome.Valid)?.path

        /**
         * Returns why [text] is no path of [style], or `null` if it is one.
         *
         * @param text the path as the operating system writes it.
         * @param style the style the path is written in; the style of the running program by default.
         * @return the problem, or `null`.
         * @since 2.0.0
         */
        public fun problemOf(text: String, style: PathStyle = PathStyle.current): FilePathProblem? =
            (PathGrammar.parse(text, style) as? PathOutcome.Invalid)?.problem

        /**
         * Returns why [name] is no single name of a path of [style], or `null` if it is one; `.` and `..` are names.
         *
         * @param name the name to check.
         * @param style the style whose rules apply; the style of the running program by default.
         * @return the problem, or `null`.
         * @since 2.0.0
         */
        public fun problemOfName(name: String, style: PathStyle = PathStyle.current): FilePathProblem? =
            PathNames.problemOf(name, style)

        /**
         * Reads the `file:` URI [uri] as an absolute path of [style].
         *
         * The scheme is read in any letter case. A POSIX path takes no host but `localhost`; a Windows path names a
         * drive, `file:///C:/…`, or a share, `file://server/share/…`. Escapes are decoded as UTF-8; a query, a
         * fragment, a broken escape, bytes that are no UTF-8 and a decoded name the style refuses fail.
         *
         * @param uri the URI to read, at most [FileLimits.MAX_URI_LENGTH] characters long.
         * @param style the style of the path; the style of the running program by default.
         * @return the path the URI names.
         * @throws IllegalArgumentException if [uri] is no `file:` URI of an absolute path of [style].
         * @since 2.0.0
         */
        public fun fromUri(uri: String, style: PathStyle = PathStyle.current): FilePath =
            pathOf(PathUris.parse(uri, style)) { problem -> "${SafeText.quoted(uri)} is no file URI: $problem" }

        /**
         * Reads the `file:` URI [uri] as an absolute path of [style], or returns `null` if it is none.
         *
         * @param uri the URI to read.
         * @param style the style of the path; the style of the running program by default.
         * @return the path the URI names, or `null`.
         * @since 2.0.0
         */
        public fun fromUriOrNull(uri: String, style: PathStyle = PathStyle.current): FilePath? =
            (PathUris.parse(uri, style) as? PathOutcome.Valid)?.path

        private fun pathOf(outcome: PathOutcome, message: (FilePathProblem) -> String): FilePath = when (outcome) {
            is PathOutcome.Valid -> outcome.path
            is PathOutcome.Invalid -> throw IllegalArgumentException(message(outcome.problem))
        }
    }
}
