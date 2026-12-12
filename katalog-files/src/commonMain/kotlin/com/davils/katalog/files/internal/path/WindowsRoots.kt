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

import com.davils.katalog.files.FilePathProblem
import com.davils.katalog.files.PathStyle

private const val EXTENDED: String = """\\?\"""
private const val DEVICE: String = """\\.\"""
private const val OBJECTS: String = """\??\"""
private const val EXTENDED_SHARE: String = """UNC\"""
private const val SHARE: String = """\\"""
private const val SEPARATOR: Char = '\\'
private const val DRIVE_MARK: Char = ':'
private const val DRIVE_LENGTH: Int = 2
private const val SHARE_PARTS: Int = 3

internal object WindowsRoots {
    fun rootOf(text: String): Rooted {
        val isDevice = text.startsWith(DEVICE) || text.startsWith(OBJECTS)
        if (isDevice) return Rooted.Refused(FilePathProblem.DeviceNamespace)
        return extendedRootOrNull(text) ?: shareRootOrNull(text) ?: driveRootOrNull(text) ?: plainRootOf(text)
    }

    fun shareRootOf(server: String, share: String, rest: String): Rooted {
        val problem = shareProblemOf(server = server, share = share)
        if (problem != null) return Rooted.Refused(problem)
        return Rooted.Found(PathRoot.Share(server = server, share = share), rest)
    }

    fun driveLetterOrNull(text: String): Char? {
        val first = text.firstOrNull()?.takeIf { character -> character in 'A'..'Z' || character in 'a'..'z' }
        val isDrive = text.getOrNull(1) == DRIVE_MARK
        return first?.takeIf { isDrive }?.uppercaseChar()
    }

    private fun extendedRootOrNull(text: String): Rooted? {
        if (!text.startsWith(EXTENDED)) return null
        val rest = text.substring(EXTENDED.length)
        val isShare = rest.startsWith(EXTENDED_SHARE, ignoreCase = true)
        return when (isShare) {
            true -> shareRootOf(rest.substring(EXTENDED_SHARE.length))
            false -> absoluteDriveOrNull(rest) ?: Rooted.Refused(FilePathProblem.DeviceNamespace)
        }
    }

    private fun shareRootOrNull(text: String): Rooted? {
        val rest = text.takeIf { candidate -> candidate.startsWith(SHARE) } ?: return null
        return shareRootOf(rest.substring(SHARE.length))
    }

    private fun shareRootOf(rest: String): Rooted {
        val parts = rest.split(SEPARATOR, limit = SHARE_PARTS)
        val share = parts.getOrNull(1).orEmpty()
        return shareRootOf(server = parts[0], share = share, rest = parts.getOrNull(2).orEmpty())
    }

    private fun shareProblemOf(server: String, share: String): FilePathProblem? {
        val isIncomplete = server.isEmpty() || share.isEmpty() || PathNames.isDot(server) || PathNames.isDot(share)
        if (isIncomplete) return FilePathProblem.InvalidRoot
        return PathNames.problemOf(server, PathStyle.Windows) ?: PathNames.problemOf(share, PathStyle.Windows)
    }

    private fun absoluteDriveOrNull(text: String): Rooted? {
        val letter = driveLetterOrNull(text)
        val isAbsolute = text.getOrNull(DRIVE_LENGTH) == SEPARATOR
        val drive = letter?.takeIf { isAbsolute } ?: return null
        return Rooted.Found(PathRoot.Drive(drive), text.substring(DRIVE_LENGTH + 1))
    }

    private fun driveRootOrNull(text: String): Rooted? {
        val letter = driveLetterOrNull(text) ?: return null
        val isAbsolute = text.getOrNull(DRIVE_LENGTH) == SEPARATOR
        return when (isAbsolute) {
            true -> Rooted.Found(PathRoot.Drive(letter), text.substring(DRIVE_LENGTH + 1))
            false -> Rooted.Found(PathRoot.DriveRelative(letter), text.substring(DRIVE_LENGTH))
        }
    }

    private fun plainRootOf(text: String): Rooted = when (text.startsWith(SEPARATOR)) {
        true -> Rooted.Found(PathRoot.Backslash, text.substring(1))
        false -> Rooted.Found(null, text)
    }

    sealed interface Rooted {
        class Found(val root: PathRoot?, val rest: String) : Rooted

        class Refused(val problem: FilePathProblem) : Rooted
    }
}
