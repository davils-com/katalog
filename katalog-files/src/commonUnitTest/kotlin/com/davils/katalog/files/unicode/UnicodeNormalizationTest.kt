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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files.unicode

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

private const val COMPOSED_E_ACUTE: String = "\u00E9"
private const val DECOMPOSED_E_ACUTE: String = "e\u0301"
private const val SYLLABLE_HAN: String = "\uD55C"
private const val JAMO_HAN: String = "\u1112\u1161\u11AB"
private const val SYLLABLE_HA: String = "\uD558"
private const val JAMO_HA: String = "\u1112\u1161"
private const val ANGSTROM_SIGN: String = "\u212B"
private const val A_WITH_RING: String = "\u00C5"
private const val DEVANAGARI_QA: String = "\u0958"
private const val DEVANAGARI_KA_NUKTA: String = "\u0915\u093C"
private const val MUSICAL_HALF_NOTE: String = "\uD834\uDD5E"
private const val MUSICAL_HALF_NOTE_PARTS: String = "\uD834\uDD57\uD834\uDD65"
private const val LONE_HIGH_SURROGATE: String = "a\uD800b"
private const val LONE_LOW_SURROGATE: String = "\uDC00\u0301"
private const val MARKS_OUT_OF_ORDER: String = "a\u0301\u0323"
private const val MARKS_IN_ORDER: String = "a\u0323\u0301"
private const val A_DOT_BELOW_ACUTE: String = "\u1EA1\u0301"
private const val LEADING_MARK: String = "\u0301e"
private const val BLOCKED_MARK: String = "e\u0301\u0301"
private const val BLOCKED_COMPOSED: String = "\u00E9\u0301"
private const val ASCII: String = "plain ascii name.txt"
private const val LATIN_ONE: String = "caf\u00E9"

class UnicodeNormalizationTest : FunSpec({
    context("composed") {
        test("composes a letter and its mark") {
            UnicodeNormalization.composed(DECOMPOSED_E_ACUTE) shouldBe COMPOSED_E_ACUTE
        }
        test("composes the jamo of a Hangul syllable with and without a trailing consonant") {
            UnicodeNormalization.composed(JAMO_HAN) shouldBe SYLLABLE_HAN
            UnicodeNormalization.composed(JAMO_HA) shouldBe SYLLABLE_HA
        }
        test("replaces a singleton by its canonical equivalent") {
            UnicodeNormalization.composed(ANGSTROM_SIGN) shouldBe A_WITH_RING
        }
        test("keeps a composition exclusion decomposed") {
            UnicodeNormalization.composed(DEVANAGARI_QA) shouldBe DEVANAGARI_KA_NUKTA
            UnicodeNormalization.composed(MUSICAL_HALF_NOTE) shouldBe MUSICAL_HALF_NOTE_PARTS
        }
        test("orders marks canonically before it composes") {
            UnicodeNormalization.composed(MARKS_OUT_OF_ORDER) shouldBe A_DOT_BELOW_ACUTE
        }
        test("composes nothing onto a mark that starts the text") {
            UnicodeNormalization.composed(LEADING_MARK) shouldBe LEADING_MARK
        }
        test("composes only the first of two marks of the same class") {
            UnicodeNormalization.composed(BLOCKED_MARK) shouldBe BLOCKED_COMPOSED
        }
        test("passes lone surrogates through") {
            UnicodeNormalization.composed(LONE_HIGH_SURROGATE) shouldBe LONE_HIGH_SURROGATE
            UnicodeNormalization.composed(LONE_LOW_SURROGATE) shouldBe LONE_LOW_SURROGATE
        }
        test("returns text below the first mark as it is") {
            UnicodeNormalization.composed(ASCII) shouldBeSameInstanceAs ASCII
        }
        test("returns the empty text") {
            UnicodeNormalization.composed("") shouldBe ""
        }
    }

    context("decomposed") {
        test("decomposes a composed letter") {
            UnicodeNormalization.decomposed(COMPOSED_E_ACUTE) shouldBe DECOMPOSED_E_ACUTE
        }
        test("decomposes a Hangul syllable into its jamo") {
            UnicodeNormalization.decomposed(SYLLABLE_HAN) shouldBe JAMO_HAN
            UnicodeNormalization.decomposed(SYLLABLE_HA) shouldBe JAMO_HA
        }
        test("decomposes a supplementary character") {
            UnicodeNormalization.decomposed(MUSICAL_HALF_NOTE) shouldBe MUSICAL_HALF_NOTE_PARTS
        }
        test("orders marks canonically") {
            UnicodeNormalization.decomposed(MARKS_OUT_OF_ORDER) shouldBe MARKS_IN_ORDER
        }
        test("returns text below the first decomposable letter as it is") {
            UnicodeNormalization.decomposed(ASCII) shouldBeSameInstanceAs ASCII
        }
        test("decomposes Latin-1 letters") {
            UnicodeNormalization.decomposed(LATIN_ONE) shouldBe "cafe\u0301"
        }
    }

    context("isComposed") {
        test("holds for composed text") {
            UnicodeNormalization.isComposed(COMPOSED_E_ACUTE).shouldBeTrue()
        }
        test("fails for decomposed text") {
            UnicodeNormalization.isComposed(DECOMPOSED_E_ACUTE).shouldBeFalse()
        }
    }

    context("limits") {
        val tooLong = "a".repeat(UnicodeNormalization.MAX_TEXT_LENGTH + 1)
        test("refuses a text above the limit in every function") {
            shouldThrow<IllegalArgumentException> { UnicodeNormalization.composed(tooLong) }
            shouldThrow<IllegalArgumentException> { UnicodeNormalization.decomposed(tooLong) }
            shouldThrow<IllegalArgumentException> { UnicodeNormalization.isComposed(tooLong) }
        }
        test("accepts a text at the limit") {
            val atLimit = "a".repeat(UnicodeNormalization.MAX_TEXT_LENGTH)
            UnicodeNormalization.composed(atLimit) shouldBeSameInstanceAs atLimit
        }
    }
})
