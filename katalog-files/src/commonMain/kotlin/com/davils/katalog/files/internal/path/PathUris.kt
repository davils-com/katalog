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

package com.davils.katalog.files.internal.path

import com.davils.katalog.files.FileLimits
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FilePathProblem
import com.davils.katalog.files.PathStyle

private const val SCHEME: String = "file:"
private const val AUTHORITY_MARK: String = "//"
private const val LOCALHOST: String = "localhost"
private const val SLASH: Char = '/'
private const val ESCAPE: Char = '%'
private const val UNRESERVED_MARKS: String = "-._~"
private const val RAW_MARKS: String = "-._~!$&'()*+,;=:@"
private const val UPPER_HEX: String = "0123456789ABCDEF"
private const val HEX_DIGITS: String = "0123456789abcdef"
private const val ESCAPE_WIDTH: Int = 3
private const val NIBBLE_BITS: Int = 4
private const val LOW_NIBBLE: Int = 0xF
private const val BYTE_MASK: Int = 0xFF
private const val DRIVE_SEGMENT_LENGTH: Int = 2
private const val ESCAPED_CURRENT: String = "%2E"
private const val ESCAPED_PARENT: String = "%2E%2E"

internal object PathUris {
    fun uriOrNull(path: FilePath): String? = when (val root = path.root) {
        PathRoot.Slash -> {
            SCHEME + AUTHORITY_MARK + namesPart(path.names)
        }

        is PathRoot.Drive -> {
            SCHEME + AUTHORITY_MARK + SLASH + root.letter + ':' + namesPart(path.names)
        }

        is PathRoot.Share -> {
            SCHEME +
                AUTHORITY_MARK +
                encoded(root.server) +
                SLASH +
                encoded(root.share) +
                namesPart(path.names)
        }

        null, PathRoot.Backslash, is PathRoot.DriveRelative -> {
            null
        }
    }

    fun parse(uri: String, style: PathStyle): PathOutcome {
        val parts = partsOrNull(uri) ?: return PathOutcome.Invalid(FilePathProblem.InvalidUri)
        return when (style) {
            PathStyle.Posix -> posixPathOf(parts)
            PathStyle.Windows -> windowsPathOf(parts)
        }
    }

    private fun namesPart(names: List<String>): String =
        names.joinToString(separator = SLASH.toString(), prefix = SLASH.toString(), transform = ::encodedName)

    private fun encodedName(name: String): String {
        if (PathNames.isCurrent(name)) return ESCAPED_CURRENT
        return ESCAPED_PARENT.takeIf { PathNames.isParent(name) } ?: encoded(name)
    }

    private fun encoded(text: String): String {
        val result = StringBuilder()
        text.encodeToByteArray().forEach { byte -> appendEncoded(result, byte.toInt() and BYTE_MASK) }
        return result.toString()
    }

    private fun appendEncoded(result: StringBuilder, value: Int) {
        val character = value.toChar()
        val isUnreserved = isAsciiLetterOrDigit(character) || character in UNRESERVED_MARKS
        when (isUnreserved) {
            true -> result.append(character)
            false -> appendEscaped(result, value)
        }
    }

    private fun appendEscaped(result: StringBuilder, value: Int) {
        result.append(ESCAPE)
        result.append(UPPER_HEX[value shr NIBBLE_BITS])
        result.append(UPPER_HEX[value and LOW_NIBBLE])
    }

    private fun partsOrNull(uri: String): UriParts? {
        val isFile = uri.length <= FileLimits.MAX_URI_LENGTH && uri.startsWith(SCHEME, ignoreCase = true)
        if (!isFile) return null
        val rest = uri.substring(SCHEME.length)
        val isPlain = rest.none { character -> character == '?' || character == '#' }
        return rest.takeIf { isPlain }?.let(::splitOrNull)
    }

    private fun splitOrNull(rest: String): UriParts? {
        val hasAuthority = rest.startsWith(AUTHORITY_MARK)
        val afterMark = rest.removePrefix(AUTHORITY_MARK)
        val slash = afterMark.indexOf(SLASH).takeIf { index -> index >= 0 } ?: afterMark.length
        val authorityText = afterMark.substring(startIndex = 0, endIndex = slash)
        val authority = authorityText.takeIf { hasAuthority }.orEmpty()
        val pathText = afterMark.substring(slash).takeIf { hasAuthority } ?: rest
        val isAuthorityOnly = hasAuthority && pathText.isEmpty()
        val isRooted = pathText.startsWith(SLASH) || isAuthorityOnly
        val segments = pathText.split(SLASH).map(::decodedOrNull)
        val decodedAuthority = decodedOrNull(authority)
        val isValid = isRooted && decodedAuthority != null && segments.all { segment -> segment != null }
        return UriParts(authority = decodedAuthority.orEmpty(), segments = segments.filterNotNull()).takeIf { isValid }
    }

    private fun posixPathOf(parts: UriParts): PathOutcome {
        val isLocal = parts.authority.isEmpty() || parts.authority.equals(LOCALHOST, ignoreCase = true)
        if (!isLocal) return PathOutcome.Invalid(FilePathProblem.InvalidUri)
        return PathGrammar.named(style = PathStyle.Posix, root = PathRoot.Slash, parts = parts.segments)
    }

    private fun windowsPathOf(parts: UriParts): PathOutcome {
        val isLocal = parts.authority.isEmpty() || parts.authority.equals(LOCALHOST, ignoreCase = true)
        val names = parts.segments.filter { segment -> segment.isNotEmpty() }
        return when (isLocal) {
            true -> drivePathOf(names)
            false -> sharePathOf(server = parts.authority, names = names)
        }
    }

    private fun drivePathOf(names: List<String>): PathOutcome {
        val first = names.firstOrNull().orEmpty()
        val letter = WindowsRoots.driveLetterOrNull(first)?.takeIf { first.length == DRIVE_SEGMENT_LENGTH }
            ?: return PathOutcome.Invalid(FilePathProblem.InvalidUri)
        return PathGrammar.named(style = PathStyle.Windows, root = PathRoot.Drive(letter), parts = names.drop(1))
    }

    private fun sharePathOf(server: String, names: List<String>): PathOutcome {
        val share = names.firstOrNull().orEmpty()
        return when (val rooted = WindowsRoots.shareRootOf(server = server, share = share, rest = "")) {
            is WindowsRoots.Rooted.Found -> {
                PathGrammar.named(style = PathStyle.Windows, root = rooted.root, parts = names.drop(1))
            }

            is WindowsRoots.Rooted.Refused -> {
                PathOutcome.Invalid(rooted.problem)
            }
        }
    }

    private fun decodedOrNull(text: String): String? {
        val bytes = bytesOrNull(text) ?: return null
        val decoded = bytes.decodeToString()
        return decoded.takeIf { candidate -> candidate.encodeToByteArray().contentEquals(bytes) }
    }

    private fun bytesOrNull(text: String): ByteArray? {
        val bytes = ByteArray(text.length)
        var count = 0
        var index = 0
        var isValid = true
        while (index < text.length && isValid) {
            val value = byteAt(text, index)
            isValid = value >= 0
            bytes[count] = value.toByte()
            count++
            index += widthOf(text[index])
        }
        return bytes.copyOf(count).takeIf { isValid }
    }

    private fun widthOf(character: Char): Int = ESCAPE_WIDTH.takeIf { character == ESCAPE } ?: 1

    private fun byteAt(text: String, index: Int): Int = when (text[index] == ESCAPE) {
        true -> escapedAt(text, index)
        false -> rawValueOf(text[index])
    }

    private fun escapedAt(text: String, index: Int): Int {
        val high = hexValueOf(text.getOrNull(index + 1))
        val low = hexValueOf(text.getOrNull(index + 2))
        val isValid = high >= 0 && low >= 0
        return (high shl NIBBLE_BITS or low).takeIf { isValid } ?: -1
    }

    private fun hexValueOf(character: Char?): Int {
        val lower = character?.takeIf { candidate -> candidate in 'A'..'F' }?.lowercaseChar() ?: character
        return lower?.let(HEX_DIGITS::indexOf) ?: -1
    }

    private fun rawValueOf(character: Char): Int {
        val isRaw = isAsciiLetterOrDigit(character) || character in RAW_MARKS
        return character.code.takeIf { isRaw } ?: -1
    }

    private fun isAsciiLetterOrDigit(character: Char): Boolean =
        character in 'a'..'z' || character in 'A'..'Z' || character in '0'..'9'

    private class UriParts(val authority: String, val segments: List<String>)
}
