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

import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.PathProblem

internal const val SEPARATOR: Char = '/'
internal const val CURRENT: String = "."
internal const val PARENT: String = ".."
internal const val LAYER_MARKER: Char = '!'
private const val PAIR_WIDTH: Int = 2
private const val DELETE: Char = '\u007f'
private const val LAST_C1: Char = '\u009f'

internal object Names {
    private val checks: List<NameCheck> = listOf(
        NameCheck(PathProblem.Empty) { name -> name.isEmpty() },
        NameCheck(PathProblem.NameTooLong) { name -> name.length > FileSystemLimits.MAX_NAME_LENGTH },
        NameCheck(PathProblem.DotName) { name -> name == CURRENT || name == PARENT },
        NameCheck(PathProblem.InvalidCharacter) { name -> hasInvalidCharacter(name) },
        NameCheck(PathProblem.LayerMarker) { name -> name.last() == LAYER_MARKER },
    )

    fun problemOf(name: String): PathProblem? = checks.firstOrNull { check -> check.isBrokenBy(name) }?.problem

    fun isName(name: String): Boolean = problemOf(name) == null

    fun hasInvalidCharacter(text: String): Boolean {
        var index = 0
        var isInvalid = false
        while (index < text.length && !isInvalid) {
            val width = widthAt(text, index)
            isInvalid = width == 0 || isControl(text[index]) || text[index] == SEPARATOR
            index += maxOf(a = width, b = 1)
        }
        return isInvalid
    }

    private fun isControl(character: Char): Boolean = character < ' ' || character in DELETE..LAST_C1

    private fun widthAt(text: String, index: Int): Int {
        val character = text[index]
        if (!character.isSurrogate()) return 1
        val next = text.getOrNull(index + 1)
        val isPair = character.isHighSurrogate() && next != null && next.isLowSurrogate()
        return PAIR_WIDTH.takeIf { isPair } ?: 0
    }

    private data class NameCheck(val problem: PathProblem, val isBrokenBy: (String) -> Boolean)
}
