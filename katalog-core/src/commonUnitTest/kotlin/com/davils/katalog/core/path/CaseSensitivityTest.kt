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

package com.davils.katalog.core.path

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val COMPOSED: String = "café"
private const val DECOMPOSED: String = "café"

class CaseSensitivityTest : FunSpec({
    context("folding") {
        test("keeps a name exactly when sensitive") {
            CaseSensitivity.Sensitive.fold("ReadMe") shouldBe "ReadMe"
            CaseSensitivity.Sensitive.isSame(first = "a", second = "A") shouldBe false
        }

        test("lowers letters without a locale when insensitive") {
            CaseSensitivity.Insensitive.fold("README") shouldBe "readme"
            CaseSensitivity.Insensitive.fold("I") shouldBe "i"
            CaseSensitivity.Insensitive.isSame(first = COMPOSED, second = DECOMPOSED) shouldBe false
        }

        test("composes to NFC and lowers when insensitive and normalised") {
            CaseSensitivity.InsensitiveNormalized.fold(DECOMPOSED.uppercase()) shouldBe COMPOSED
            CaseSensitivity.InsensitiveNormalized.isSame(first = COMPOSED, second = DECOMPOSED) shouldBe true
        }
    }
})
