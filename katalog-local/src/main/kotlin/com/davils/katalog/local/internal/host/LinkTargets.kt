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

package com.davils.katalog.local.internal.host

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private const val POSIX_ROOT: String = "/"
private const val DRIVE_LENGTH: Int = 3
private const val NT_PREFIX: String = """\??\"""
private const val EXTENDED_PREFIX: String = """\\?\"""

internal object LinkTargets {
    fun parse(target: String, style: PathStyle, driveText: String): LinkTarget? {
        val isUsable = target.isNotEmpty() && target.length <= LocalLimits.MAX_LINK_TARGET_LENGTH && '\u0000' !in target
        if (!isUsable) return null
        return when (style) {
            PathStyle.Posix -> parsePosix(target)
            PathStyle.Windows -> parseWindows(target, driveText)
        }
    }

    fun combine(base: List<String>, names: List<String>): List<String> =
        names.fold(base) { combined, name -> stepped(combined, name) }

    private fun stepped(combined: List<String>, name: String): List<String> {
        if (name == CURRENT) return combined
        val descended = combined + name
        return combined.dropLast(1).takeIf { name == PARENT } ?: descended
    }

    private fun parsePosix(target: String): LinkTarget {
        val names = target.split('/').filter { name -> name.isNotEmpty() }
        return LinkTarget(rootText = POSIX_ROOT.takeIf { target.startsWith(POSIX_ROOT) }, names = names)
    }

    private fun parseWindows(target: String, driveText: String): LinkTarget? {
        val plain = stripped(target)
        val rooted = driveRooted(plain)
        if (plain != target || rooted != null) return rooted
        return rootedOrRelative(plain, driveText)
    }

    private fun driveRooted(target: String): LinkTarget? {
        if (!isDriveRooted(target)) return null
        return LinkTarget(rootText = driveOf(target), names = windowsNames(target).drop(1))
    }

    private fun rootedOrRelative(target: String, driveText: String): LinkTarget? {
        val isShare = target.startsWith("""\\""") || target.startsWith("//")
        val isDriveRelative = target.length > 1 && target[1] == ':'
        if (isShare || isDriveRelative) return null
        val isRooted = target.startsWith('\\') || target.startsWith('/')
        return LinkTarget(rootText = driveText.takeIf { isRooted }, names = windowsNames(target))
    }

    private fun windowsNames(target: String): List<String> =
        target.split('\\', '/').filter { name -> name.isNotEmpty() }

    private fun stripped(target: String): String {
        val prefix = listOf(NT_PREFIX, EXTENDED_PREFIX).firstOrNull { candidate -> target.startsWith(candidate) }
        if (prefix == null) return target
        return target.removePrefix(prefix)
    }

    private fun isDriveRooted(target: String): Boolean = target.length >= DRIVE_LENGTH &&
        target[0].uppercaseChar() in 'A'..'Z' &&
        target[1] == ':' &&
        (target[2] == '\\' || target[2] == '/')

    private fun driveOf(target: String): String = target.substring(startIndex = 0, endIndex = 2).uppercase() + '\\'
}
