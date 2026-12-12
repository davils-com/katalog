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

package com.davils.katalog.files.internal.jni

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val TEXT: String = "grün"
private const val UTF8_BYTES: Int = 5

class DirectTextTest : FunSpec({
    context("handing text to the native library") {
        test("counts the bytes of UTF-8 text") {
            val text = DirectText.utf8(TEXT)

            text.length shouldBe UTF8_BYTES
            DirectBytes.bytesOf(text.buffer, text.length).decodeToString() shouldBe TEXT
        }

        test("counts the code units of UTF-16 text") {
            val text = DirectText.utf16(TEXT)

            text.length shouldBe TEXT.length
            DirectBytes.bytesOf(text.buffer, text.length * Char.SIZE_BYTES).toString(Charsets.UTF_16LE) shouldBe TEXT
        }
    }
})
