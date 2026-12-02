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

package com.davils.katalog.core.internal.grammar

import com.davils.katalog.core.path.PathProblem
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle

private const val DRIVE_LENGTH: Int = 2
private const val SHARE_PREFIX: String = """\\"""
private const val WINDOWS_SEPARATOR: Char = '\\'
private const val SHARE_PARTS: Int = 3
private const val LOCALHOST: String = "localhost"

internal object FileRoots {
    fun isDrive(segment: String): Boolean = looksLikeDrive(segment) && segment[0] in 'A'..'Z'

    fun isShare(segment: String): Boolean {
        if (!segment.startsWith(SHARE_PREFIX)) return false
        val parts = segment.substring(SHARE_PREFIX.length).split(WINDOWS_SEPARATOR)
        return parts.size == 2 && shareToken(server = parts[0], share = parts[1]) == segment
    }

    fun isRoot(segment: String?): Boolean = segment != null && (isDrive(segment) || isShare(segment))

    fun looksLikeRoot(segment: String?): Boolean =
        segment != null && (looksLikeDrive(segment) || segment.startsWith(SHARE_PREFIX))

    fun parse(text: String): Parsed<List<String>, PathProblem> {
        val local = localOf(text) ?: return shared(text.removePrefix(SEPARATOR.toString().repeat(2)))
        return rootedOrPosix(local)
    }

    fun render(segments: List<String>): String {
        val first = segments.firstOrNull()
        if (first == null || !isShare(first)) return SEPARATOR + segments.joinToString(SEPARATOR.toString())
        val share = first.replace(oldChar = WINDOWS_SEPARATOR, newChar = SEPARATOR)
        return (listOf(share) + segments.drop(1)).joinToString(SEPARATOR.toString())
    }

    fun shareToken(server: String, share: String): String? {
        val isValid = HostPath.problemOfName(server, PathStyle.Windows) == null &&
            HostPath.problemOfName(share, PathStyle.Windows) == null
        return (SHARE_PREFIX + server + WINDOWS_SEPARATOR + share).takeIf { isValid }
    }

    private fun localOf(text: String): String? {
        val isShare = text.startsWith(SEPARATOR.toString().repeat(2))
        val isLocal = !isShare && (text.isEmpty() || text.startsWith(SEPARATOR))
        if (isShare || isLocal) return text.takeIf { isLocal }
        val authority = text.substringBefore(SEPARATOR)
        return text.substring(authority.length).takeIf { authority.equals(LOCALHOST, ignoreCase = true) }
    }

    private fun shared(text: String): Parsed<List<String>, PathProblem> {
        val parts = text.split(SEPARATOR, limit = SHARE_PARTS)
        val token = shareToken(server = parts[0], share = parts.getOrNull(1).orEmpty())
            ?: return Parsed.Invalid(PathProblem.InvalidRoot)
        return below(token = token, rest = parts.getOrNull(2).orEmpty())
    }

    private fun rootedOrPosix(text: String): Parsed<List<String>, PathProblem> {
        val body = text.removePrefix(SEPARATOR.toString())
        val isDrive = looksLikeDrive(body.take(DRIVE_LENGTH)) &&
            (body.length == DRIVE_LENGTH || body[DRIVE_LENGTH] == SEPARATOR)
        if (isDrive) return below(token = body.take(DRIVE_LENGTH).uppercase(), rest = body.drop(DRIVE_LENGTH))
        val parsed = Segments.normalise(body, emptyList())
        val isAmbiguous = looksLikeRoot(parsed.valueOrNull()?.firstOrNull())
        return Parsed.Invalid(PathProblem.InvalidRoot).takeIf { isAmbiguous } ?: parsed
    }

    private fun below(token: String, rest: String): Parsed<List<String>, PathProblem> {
        val parsed = Segments.normalise(rest, emptyList())
        val segments = parsed.valueOrNull() ?: return parsed
        return Parsed.Valid(listOf(token) + segments)
    }

    private fun looksLikeDrive(segment: String): Boolean =
        segment.length == DRIVE_LENGTH && segment[1] == ':' && segment[0].lowercaseChar() in 'a'..'z'
}
