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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import java.text.Normalizer

private const val MAX_CODE_POINTS: Int = 10
private const val FIRST_SURROGATE: Int = 0xD800
private const val LAST_SURROGATE: Int = 0xDFFF

private val surrogates: IntRange = FIRST_SURROGATE..LAST_SURROGATE

private val everyCodePoint: List<Int> =
    (Character.MIN_CODE_POINT..Character.MAX_CODE_POINT).filter { codePoint -> codePoint !in surrogates }

private val markHeavyCodePoints: Arb<Int> = Arb.int(0x0300..0x036F)

private fun textOf(codePoint: Int): String = Character.toString(codePoint)

private fun jdkComposed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

private fun jdkDecomposed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)

class UnicodeNormalizationJdkTest : FunSpec({
    test("composes every code point as the JDK does") {
        val differing = everyCodePoint.filter { codePoint ->
            val text = textOf(codePoint)
            UnicodeNormalization.composed(text) != jdkComposed(text)
        }
        differing.shouldBeEmpty()
    }

    test("decomposes every code point as the JDK does") {
        val differing = everyCodePoint.filter { codePoint ->
            val text = textOf(codePoint)
            UnicodeNormalization.decomposed(text) != jdkDecomposed(text)
        }
        differing.shouldBeEmpty()
    }

    test("recomposes the decomposition of every code point as the JDK does") {
        val differing = everyCodePoint.filter { codePoint ->
            val decomposed = jdkDecomposed(textOf(codePoint))
            UnicodeNormalization.composed(decomposed) != jdkComposed(decomposed)
        }
        differing.shouldBeEmpty()
    }

    test("normalises sequences of letters and marks as the JDK does") {
        val letters = Arb.int(0x0041..0x024F)
        val codePoints = Arb.list(Arb.choice(letters, markHeavyCodePoints), 0..MAX_CODE_POINTS)
        checkAll(codePoints) { sequence ->
            val text = sequence.joinToString("") { codePoint -> textOf(codePoint) }
            UnicodeNormalization.composed(text) shouldBe jdkComposed(text)
            UnicodeNormalization.decomposed(text) shouldBe jdkDecomposed(text)
        }
    }
})
