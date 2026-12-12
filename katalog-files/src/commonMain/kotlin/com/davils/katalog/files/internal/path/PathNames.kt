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
import com.davils.katalog.files.FilePathProblem
import com.davils.katalog.files.PathStyle

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private const val NUL: Char = '\u0000'
private const val FIRST_PRINTABLE: Char = ' '
private const val POSIX_SEPARATOR: Char = '/'
private const val WINDOWS_FORBIDDEN: String = """<>:"|?*/\"""
private const val PAIR_WIDTH: Int = 2
private const val NUMBERED_LENGTH: Int = 4
private const val DEVICE_DIGITS: String = "0123456789\u00B9\u00B2\u00B3"
private val DEVICES: Set<String> = setOf("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$", "CLOCK$")
private val NUMBERED_DEVICES: Set<String> = setOf("COM", "LPT")

internal object PathNames {
    private val posixChecks: List<NameCheck> = listOf(
        NameCheck(FilePathProblem.EmptyName) { name -> name.isEmpty() },
        NameCheck(FilePathProblem.InvalidCharacter) { name -> POSIX_SEPARATOR in name || NUL in name },
        NameCheck(FilePathProblem.InvalidCharacter) { name -> hasUnpairedSurrogate(name) },
        NameCheck(FilePathProblem.NameTooLong) { name -> name.encodeToByteArray().size > FileLimits.MAX_NAME_LENGTH },
    )

    private val windowsChecks: List<NameCheck> = listOf(
        NameCheck(FilePathProblem.EmptyName) { name -> name.isEmpty() },
        NameCheck(FilePathProblem.InvalidCharacter) { name -> name.any(::isForbiddenOnWindows) },
        NameCheck(FilePathProblem.InvalidCharacter) { name -> hasUnpairedSurrogate(name) },
        NameCheck(FilePathProblem.TrailingDotOrSpace) { name -> !isDot(name) && hasTrailingDotOrSpace(name) },
        NameCheck(FilePathProblem.ReservedName) { name -> isReserved(name) },
        NameCheck(FilePathProblem.NameTooLong) { name -> name.length > FileLimits.MAX_NAME_LENGTH },
    )

    fun isDot(name: String): Boolean = name == CURRENT || name == PARENT

    fun isParent(name: String): Boolean = name == PARENT

    fun isCurrent(name: String): Boolean = name == CURRENT

    fun stemOf(name: String): String {
        val dot = name.lastIndexOf(CURRENT)
        val hasExtension = dot > 0 && !isDot(name)
        return when (hasExtension) {
            true -> name.substring(startIndex = 0, endIndex = dot)
            false -> name
        }
    }

    fun problemOf(name: String, style: PathStyle): FilePathProblem? {
        val checks = when (style) {
            PathStyle.Posix -> posixChecks
            PathStyle.Windows -> windowsChecks
        }
        return checks.firstOrNull { check -> check.isBrokenBy(name) }?.problem
    }

    fun hasUnpairedSurrogate(text: String): Boolean {
        var index = 0
        var isUnpaired = false
        while (index < text.length && !isUnpaired) {
            val width = widthAt(text, index)
            isUnpaired = width == 0
            index += maxOf(a = width, b = 1)
        }
        return isUnpaired
    }

    private fun widthAt(text: String, index: Int): Int {
        val character = text[index]
        if (!character.isSurrogate()) return 1
        val next = text.getOrNull(index + 1)
        val isPair = character.isHighSurrogate() && next != null && next.isLowSurrogate()
        return PAIR_WIDTH.takeIf { isPair } ?: 0
    }

    private fun isForbiddenOnWindows(character: Char): Boolean =
        character < FIRST_PRINTABLE || character in WINDOWS_FORBIDDEN

    private fun hasTrailingDotOrSpace(name: String): Boolean = name.endsWith('.') || name.endsWith(' ')

    private fun isReserved(name: String): Boolean {
        val stem = name.substringBefore('.').trimEnd(' ')
        val upper = stem.uppercase()
        return upper in DEVICES || isNumberedDevice(upper)
    }

    private fun isNumberedDevice(stem: String): Boolean {
        val prefix = stem.take(NUMBERED_LENGTH - 1)
        return stem.length == NUMBERED_LENGTH && prefix in NUMBERED_DEVICES && stem.last() in DEVICE_DIGITS
    }

    private class NameCheck(val problem: FilePathProblem, val isBrokenBy: (String) -> Boolean)
}
