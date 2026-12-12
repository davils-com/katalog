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

import com.davils.kore.core.annotation.DavilsInternal

private const val FIRST_COMBINING: Char = '\u0300'
private const val FIRST_DECOMPOSABLE: Char = '\u00C0'

/**
 * The canonical normalisation forms of Unicode, NFC and NFD, the same on every target.
 *
 * Kotlin/Native offers no normalisation of its own, so Katalog carries the tables of the Unicode version of the JDK it
 * is built with; a test on the JVM compares them with `java.text.Normalizer` for every code point. Katalog compares
 * the names of entries in their composed form, so that a name typed on one system finds the entry another system
 * wrote decomposed. A lone surrogate passes through unchanged. Every function is pure and safe to call from any thread.
 *
 * Katalog shares this object between its modules; it is not meant for applications and changes only in a major
 * version once another module uses it.
 *
 * @since 2.0.0
 */
@DavilsInternal
public object UnicodeNormalization {
    /**
     * The longest text, in UTF-16 code units, that a function of this object accepts.
     *
     * @since 2.0.0
     */
    public const val MAX_TEXT_LENGTH: Int = 1_048_576

    private val tables: NormalizationData by lazy { NormalizationData() }

    /**
     * Returns [text] in normalisation form C: canonically decomposed and composed again.
     *
     * @param text the text to normalise, at most [MAX_TEXT_LENGTH] code units long.
     * @return the composed text, or [text] itself when it is composed already.
     * @throws IllegalArgumentException if [text] is longer than [MAX_TEXT_LENGTH].
     * @since 2.0.0
     */
    public fun composed(text: String): String {
        checkLength(text)
        if (text.isBelow(FIRST_COMBINING)) return text
        val codePoints = decomposedCodePoints(text, tables)
        composeInPlace(codePoints, tables)
        return codePoints.toText()
    }

    /**
     * Returns [text] in normalisation form D: canonically decomposed and canonically ordered.
     *
     * @param text the text to normalise, at most [MAX_TEXT_LENGTH] code units long.
     * @return the decomposed text, or [text] itself when it is decomposed already.
     * @throws IllegalArgumentException if [text] is longer than [MAX_TEXT_LENGTH].
     * @since 2.0.0
     */
    public fun decomposed(text: String): String {
        checkLength(text)
        if (text.isBelow(FIRST_DECOMPOSABLE)) return text
        return decomposedCodePoints(text, tables).toText()
    }

    /**
     * Tells whether [text] is in normalisation form C already.
     *
     * @param text the text to check, at most [MAX_TEXT_LENGTH] code units long.
     * @return `true` if [composed] would return the same text.
     * @throws IllegalArgumentException if [text] is longer than [MAX_TEXT_LENGTH].
     * @since 2.0.0
     */
    public fun isComposed(text: String): Boolean = composed(text) == text

    private fun checkLength(text: String) {
        require(text.length <= MAX_TEXT_LENGTH) { "The text is longer than $MAX_TEXT_LENGTH code units." }
    }

    private fun String.isBelow(limit: Char): Boolean = all { char -> char < limit }
}
