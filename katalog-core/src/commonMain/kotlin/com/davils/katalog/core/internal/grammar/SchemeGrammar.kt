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

private const val SCHEME_SYMBOLS: String = "+-."

internal object SchemeGrammar {
    fun lowered(text: String): String = buildString(text.length) {
        text.forEach { character -> append(character.takeUnless { it in 'A'..'Z' } ?: character.lowercaseChar()) }
    }

    fun isValid(text: String): Boolean {
        val isSized = text.length in 1..FileSystemLimits.MAX_SCHEME_LENGTH
        return isSized && text[0] in 'a'..'z' && text.all { character -> isSchemeCharacter(character) }
    }

    private fun isSchemeCharacter(character: Char): Boolean =
        character in 'a'..'z' || character in '0'..'9' || character in SCHEME_SYMBOLS
}
