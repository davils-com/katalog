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

package com.davils.katalog.files.unicode

private const val SYLLABLE_BASE: Int = 0xAC00
private const val LEADING_BASE: Int = 0x1100
private const val VOWEL_BASE: Int = 0x1161
private const val TRAILING_BASE: Int = 0x11A7
private const val LEADING_COUNT: Int = 19
private const val VOWEL_COUNT: Int = 21
private const val TRAILING_COUNT: Int = 28
private const val BLOCK_COUNT: Int = VOWEL_COUNT * TRAILING_COUNT
private const val SYLLABLE_COUNT: Int = LEADING_COUNT * BLOCK_COUNT

internal fun isHangulSyllable(codePoint: Int): Boolean = codePoint - SYLLABLE_BASE in 0 until SYLLABLE_COUNT

internal fun appendHangulDecomposition(syllable: Int, target: CodePoints) {
    val index = syllable - SYLLABLE_BASE
    val trailing = TRAILING_BASE + index % TRAILING_COUNT
    target.add(LEADING_BASE + index / BLOCK_COUNT)
    target.add(VOWEL_BASE + index % BLOCK_COUNT / TRAILING_COUNT)
    if (trailing != TRAILING_BASE) target.add(trailing)
}

internal fun hangulCompositionOf(first: Int, second: Int): Int? {
    val leading = first - LEADING_BASE
    val vowel = second - VOWEL_BASE
    val isLeadingAndVowel = leading in 0 until LEADING_COUNT && vowel in 0 until VOWEL_COUNT
    if (isLeadingAndVowel) return SYLLABLE_BASE + (leading * VOWEL_COUNT + vowel) * TRAILING_COUNT
    val syllable = first - SYLLABLE_BASE
    val trailing = second - TRAILING_BASE
    val isOpenSyllable = syllable in 0 until SYLLABLE_COUNT && syllable % TRAILING_COUNT == 0
    val isSyllableAndTrailing = isOpenSyllable && trailing in 1 until TRAILING_COUNT
    return (first + trailing).takeIf { isSyllableAndTrailing }
}
