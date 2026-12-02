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

package com.davils.katalog.directories

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private const val POSIX_SEPARATOR: Char = '/'
private const val WINDOWS_SEPARATOR: Char = '\\'
private const val EXTENDED: String = """\\?\"""
private const val DEVICE: String = """\\.\"""
private const val OBJECTS: String = """\??\"""
private const val EXTENDED_SHARE: String = """UNC\"""
private const val SHARE: String = """\\"""
private const val DRIVE_LENGTH: Int = 3
private const val PAIR_WIDTH: Int = 2
private const val SHARE_PARTS: Int = 3
private const val WINDOWS_FORBIDDEN: String = """<>:"|?*/\"""

internal object HostPathGrammar {
    private val sizeChecks: List<Check> = listOf(
        Check(HostPathProblem.Empty) { text -> text.isEmpty() },
        Check(HostPathProblem.TooLong) { text -> text.length > DirectoriesLimits.MAX_PATH_LENGTH },
    )

    private val posixChecks: List<Check> = listOf(
        Check(HostPathProblem.InvalidCharacter) { name -> name.isEmpty() || name == CURRENT },
        Check(HostPathProblem.ParentName) { name -> name == PARENT },
        Check(HostPathProblem.InvalidCharacter) { name -> POSIX_SEPARATOR in name || hasHiddenCharacter(name) },
        Check(HostPathProblem.NameTooLong) { name -> utf8Length(name) > DirectoriesLimits.MAX_NAME_LENGTH },
    )

    private val windowsChecks: List<Check> = listOf(
        Check(HostPathProblem.InvalidCharacter) { name -> name.isEmpty() || name == CURRENT },
        Check(HostPathProblem.ParentName) { name -> name == PARENT },
        Check(HostPathProblem.InvalidCharacter) { name -> name.any { character -> character in WINDOWS_FORBIDDEN } },
        Check(HostPathProblem.InvalidCharacter) { name -> hasHiddenCharacter(name) },
        Check(HostPathProblem.TrailingDotOrSpace) { name -> name.endsWith('.') || name.endsWith(' ') },
        Check(HostPathProblem.ReservedName) { name -> WindowsNames.isReserved(name) },
        Check(HostPathProblem.NameTooLong) { name -> name.length > DirectoriesLimits.MAX_NAME_LENGTH },
    )

    fun parse(text: String, style: PathStyle): ParsedHostPath {
        val problem = sizeChecks.problemOf(text) ?: return parseSized(text, style)
        return ParsedHostPath.Invalid(problem)
    }

    fun problemOfName(name: String, style: PathStyle): HostPathProblem? = when (style) {
        PathStyle.Posix -> posixChecks.problemOf(name)
        PathStyle.Windows -> windowsChecks.problemOf(name)
    }

    private fun parseSized(text: String, style: PathStyle): ParsedHostPath = when (style) {
        PathStyle.Posix -> parsePosix(text)
        PathStyle.Windows -> parseWindows(text.replace(oldChar = POSIX_SEPARATOR, newChar = WINDOWS_SEPARATOR))
    }

    private fun parsePosix(text: String): ParsedHostPath {
        if (!text.startsWith(POSIX_SEPARATOR)) return ParsedHostPath.Invalid(HostPathProblem.NotAbsolute)
        return named(PathStyle.Posix, HostRoot.Slash, text.substring(1).split(POSIX_SEPARATOR))
    }

    private fun parseWindows(text: String): ParsedHostPath = when (val rooted = rootOf(text)) {
        is Rooted.Found -> named(PathStyle.Windows, rooted.root, rooted.rest.split(WINDOWS_SEPARATOR))
        is Rooted.Refused -> ParsedHostPath.Invalid(rooted.problem)
    }

    private fun rootOf(text: String): Rooted {
        val isDevice = text.startsWith(DEVICE) || text.startsWith(OBJECTS)
        if (isDevice) return Rooted.Refused(HostPathProblem.DeviceNamespace)
        return extendedRootOrNull(text) ?: shareRootOrNull(text) ?: driveRootOf(text)
    }

    private fun extendedRootOrNull(text: String): Rooted? {
        if (!text.startsWith(EXTENDED)) return null
        val rest = text.substring(EXTENDED.length)
        val isShare = rest.startsWith(EXTENDED_SHARE, ignoreCase = true)
        return when (isShare) {
            true -> shareRootOf(rest.substring(EXTENDED_SHARE.length))
            false -> driveRootOf(rest).asDevice()
        }
    }

    private fun Rooted.asDevice(): Rooted = this as? Rooted.Found ?: Rooted.Refused(HostPathProblem.DeviceNamespace)

    private fun shareRootOrNull(text: String): Rooted? {
        val rest = text.takeIf { candidate -> candidate.startsWith(SHARE) } ?: return null
        return shareRootOf(rest.substring(SHARE.length))
    }

    private fun driveRootOf(text: String): Rooted {
        val isDrive = text.length >= DRIVE_LENGTH && text[1] == ':' && text[2] == WINDOWS_SEPARATOR
        val letter = text.firstOrNull()?.uppercaseChar()
        val drive = letter?.takeIf { candidate -> isDrive && candidate in 'A'..'Z' }
            ?: return Rooted.Refused(HostPathProblem.NotAbsolute)
        return Rooted.Found(HostRoot.Drive(drive), text.substring(DRIVE_LENGTH))
    }

    private fun shareRootOf(rest: String): Rooted {
        val parts = rest.split(WINDOWS_SEPARATOR, limit = SHARE_PARTS)
        val server = parts[0]
        val share = parts.getOrNull(1).orEmpty()
        val problem = shareProblemOf(server = server, share = share)
        if (problem != null) return Rooted.Refused(problem)
        return Rooted.Found(HostRoot.Share(server = server, share = share), parts.getOrNull(2).orEmpty())
    }

    private fun shareProblemOf(server: String, share: String): HostPathProblem? {
        if (server.isEmpty() || share.isEmpty()) return HostPathProblem.NotAbsolute
        return windowsChecks.problemOf(server) ?: windowsChecks.problemOf(share)
    }

    private fun named(style: PathStyle, root: HostRoot, parts: List<String>): ParsedHostPath {
        val names = parts.filter { part -> part.isNotEmpty() && part != CURRENT }
        val problem = names.firstNotNullOfOrNull { name -> problemOfName(name, style) }
        if (problem != null) return ParsedHostPath.Invalid(problem)
        return ParsedHostPath.Valid(HostPath(style = style, root = root, names = names))
    }

    private fun hasHiddenCharacter(name: String): Boolean {
        var index = 0
        var isHidden = false
        while (index < name.length && !isHidden) {
            val width = widthAt(name, index)
            isHidden = width == 0 || name[index].isISOControl()
            index += maxOf(a = width, b = 1)
        }
        return isHidden
    }

    private fun widthAt(text: String, index: Int): Int {
        val character = text[index]
        if (!character.isSurrogate()) return 1
        val next = text.getOrNull(index + 1)
        val isPair = character.isHighSurrogate() && next != null && next.isLowSurrogate()
        return PAIR_WIDTH.takeIf { isPair } ?: 0
    }

    private fun utf8Length(name: String): Int = name.encodeToByteArray().size

    private fun List<Check>.problemOf(text: String): HostPathProblem? =
        firstOrNull { check -> check.isBrokenBy(text) }?.problem

    private data class Check(val problem: HostPathProblem, val isBrokenBy: (String) -> Boolean)

    private sealed interface Rooted {
        class Found(val root: HostRoot, val rest: String) : Rooted

        class Refused(val problem: HostPathProblem) : Rooted
    }
}
