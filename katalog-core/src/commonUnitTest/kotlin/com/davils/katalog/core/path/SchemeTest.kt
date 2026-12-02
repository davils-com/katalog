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

import com.davils.katalog.core.limit.FileSystemLimits
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class SchemeTest : FunSpec({
    context("creating a scheme") {
        test("lowers the ASCII letters") {
            Scheme.of("Memory").value shouldBe "memory"
            Scheme.of("a+b-c.d1").toString() shouldBe "a+b-c.d1"
        }

        test("refuses what is no scheme") {
            Scheme.ofOrNull("") shouldBe null
            Scheme.ofOrNull("1abc") shouldBe null
            Scheme.ofOrNull("ab_c") shouldBe null
            Scheme.ofOrNull("Key") shouldBe null
        }

        test("accepts the longest scheme and refuses one longer") {
            val longest = Scheme.ofOrNull("a".repeat(FileSystemLimits.MAX_SCHEME_LENGTH))
            longest?.run { value.length } shouldBe FileSystemLimits.MAX_SCHEME_LENGTH
            Scheme.ofOrNull("a".repeat(FileSystemLimits.MAX_SCHEME_LENGTH + 1)) shouldBe null
        }

        test("throws with the text escaped") {
            shouldThrow<IllegalArgumentException> { Scheme.of("bad\u0000") }.message shouldContain "\\u{0000}"
        }
    }

    context("checking a scheme") {
        test("tells a canonical scheme apart") {
            Scheme.isValid("file") shouldBe true
            Scheme.isValid("File") shouldBe false
        }

        test("orders schemes by their text") {
            (Scheme.of("a") < Scheme.of("b")) shouldBe true
            Scheme.FILE.value shouldBe "file"
        }
    }
})
