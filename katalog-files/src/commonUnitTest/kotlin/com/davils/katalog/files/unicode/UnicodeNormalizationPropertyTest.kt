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
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll

private const val MAX_PARTS: Int = 12

private val parts: List<String> = listOf(
    "a", "e", "o", "u", "A", "\u00E9", "\u00C5", "\u0301", "\u0300", "\u0323", "\u0327", "\u0308", "\u0302",
    "\u1100", "\u1161", "\u11A8", "\uAC00", "\uD55C", "\u0915", "\u093C", "\u0958", "\u212B", "\u1E09",
    "\uD834\uDD57", "\uD834\uDD65", "\u0F71", "\u0F72", "\u0F73", "\u0B47", "\u0B3E", "\uD800", "x",
)

private val texts: Arb<String> = Arb.list(Arb.element(parts), 0..MAX_PARTS).map { chosen -> chosen.joinToString("") }

class UnicodeNormalizationPropertyTest : FunSpec({
    test("composing is idempotent and agrees with composing the decomposed form") {
        checkAll(texts) { text ->
            val composed = UnicodeNormalization.composed(text)
            UnicodeNormalization.composed(composed) shouldBe composed
            UnicodeNormalization.composed(UnicodeNormalization.decomposed(text)) shouldBe composed
            UnicodeNormalization.isComposed(composed).shouldBeTrue()
        }
    }

    test("decomposing is idempotent and agrees with decomposing the composed form") {
        checkAll(texts) { text ->
            val decomposed = UnicodeNormalization.decomposed(text)
            UnicodeNormalization.decomposed(decomposed) shouldBe decomposed
            UnicodeNormalization.decomposed(UnicodeNormalization.composed(text)) shouldBe decomposed
        }
    }
})
