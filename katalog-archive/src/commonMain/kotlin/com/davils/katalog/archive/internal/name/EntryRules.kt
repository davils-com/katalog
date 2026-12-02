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

package com.davils.katalog.archive.internal.name

import com.davils.katalog.archive.UnsafeEntryReason
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.HostPathProblem
import com.davils.katalog.directories.PathStyle

internal class EntryRules(private val limits: ReadLimits) {
    fun reasonFor(name: String): UnsafeEntryReason? {
        if (name.length > limits.maxNameLength) return UnsafeEntryReason.NameTooLong
        val segments = name.removeSuffix(SEPARATOR).split(SEPARATOR)
        val reason = CHECKS.firstNotNullOfOrNull { check ->
            check.reason.takeIf {
                check.applies(
                    this,
                    name,
                    segments,
                )
            }
        }
        return reason ?: windowsReason(segments)
    }

    private fun isTooLong(segments: List<String>): Boolean =
        segments.any { segment -> segment.length > limits.maxSegmentLength }

    private fun windowsReason(segments: List<String>): UnsafeEntryReason? {
        val problem = segments.firstNotNullOfOrNull { segment -> HostPath.problemOfName(segment, PathStyle.Windows) }
        return problem?.let(WINDOWS_REASONS::getValue)
    }

    private data class Check(val reason: UnsafeEntryReason, val applies: EntryRules.(String, List<String>) -> Boolean)

    private companion object {
        private const val SEPARATOR: String = "/"
        private const val PARENT: String = ".."
        private const val CURRENT: String = "."
        private const val LAYER: Char = '!'
        private const val BACKSLASH: Char = '\\'
        private const val DRIVE_LENGTH: Int = 2
        private const val DELETE: Char = '\u007F'
        private const val LAST_C1: Char = '\u009F'
        private const val INVISIBLE: String =
            "\u00AD\u061C\u180E\u200B\u200C\u200D\u200E\u200F\u202A\u202B\u202C\u202D\u202E" +
                "\u2060\u2061\u2062\u2063\u2064\u2066\u2067\u2068\u2069\uFEFF"

        private val CHECKS: List<Check> = listOf(
            Check(UnsafeEntryReason.SegmentTooLong) { _, segments -> isTooLong(segments) },
            Check(UnsafeEntryReason.Backslash) { name, _ -> BACKSLASH in name },
            Check(UnsafeEntryReason.ControlCharacter) { name, _ -> name.any(::isControl) },
            Check(UnsafeEntryReason.InvisibleCharacter) { name, _ -> name.any { character -> character in INVISIBLE } },
            Check(UnsafeEntryReason.AbsolutePath) { name, _ -> name.startsWith(SEPARATOR) || isDrive(name) },
            Check(UnsafeEntryReason.ParentReference) { _, segments -> PARENT in segments },
            Check(UnsafeEntryReason.CurrentReference) { _, segments -> CURRENT in segments },
            Check(UnsafeEntryReason.EmptySegment) { _, segments -> segments.any(String::isEmpty) },
            Check(UnsafeEntryReason.LayerSeparator) { _, segments -> segments.any { it.endsWith(LAYER) } },
            Check(UnsafeEntryReason.ReservedName) { _, segments -> segments.any(ReservedNames::isReserved) },
        )

        private val WINDOWS_REASONS: Map<HostPathProblem, UnsafeEntryReason> = mapOf(
            HostPathProblem.Empty to UnsafeEntryReason.EmptySegment,
            HostPathProblem.TooLong to UnsafeEntryReason.SegmentTooLong,
            HostPathProblem.NotAbsolute to UnsafeEntryReason.WindowsCharacter,
            HostPathProblem.DeviceNamespace to UnsafeEntryReason.WindowsDeviceName,
            HostPathProblem.ParentName to UnsafeEntryReason.ParentReference,
            HostPathProblem.InvalidCharacter to UnsafeEntryReason.WindowsCharacter,
            HostPathProblem.ReservedName to UnsafeEntryReason.WindowsDeviceName,
            HostPathProblem.TrailingDotOrSpace to UnsafeEntryReason.TrailingDotOrSpace,
            HostPathProblem.NameTooLong to UnsafeEntryReason.SegmentTooLong,
        )

        private fun isControl(character: Char): Boolean = character < ' ' || character in DELETE..LAST_C1

        private fun isDrive(name: String): Boolean = name.length >= DRIVE_LENGTH && name[0].isLetter() && name[1] == ':'
    }
}
