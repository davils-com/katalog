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

package com.davils.katalog.core.internal.append

import com.davils.katalog.core.path.Path

private const val TAB: Char = '\t'
private const val LINE_SEPARATOR: Char = '\u2028'
private const val PARAGRAPH_SEPARATOR: Char = '\u2029'

internal object LineText {
    fun isLine(text: String): Boolean = text.indices.none { index -> isRefused(text, index) }

    fun rotated(path: Path, keep: Int): List<Path> {
        val base = path.nameWithoutExtension.orEmpty()
        val suffix = path.extension?.let { extension -> ".$extension" }.orEmpty()
        val rotated = (1..keep).mapNotNull { index -> path.sibling("$base.$index$suffix") }
        return listOf(path) + rotated
    }

    private fun isRefused(text: String, index: Int): Boolean {
        val char = text[index]
        val isControl = char.isISOControl() && char != TAB
        val isBreak = isControl || char == LINE_SEPARATOR || char == PARAGRAPH_SEPARATOR
        val isLoneHigh = char.isHighSurrogate() && text.getOrNull(index + 1)?.isLowSurrogate() != true
        val isLoneLow = char.isLowSurrogate() && text.getOrNull(index - 1)?.isHighSurrogate() != true
        return isBreak || isLoneHigh || isLoneLow
    }
}
