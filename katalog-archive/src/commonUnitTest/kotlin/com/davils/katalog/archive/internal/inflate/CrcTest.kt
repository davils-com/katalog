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

package com.davils.katalog.archive.internal.inflate

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val CHECK_VALUE: Int = -0x340bc6da

class CrcTest : FunSpec({
    context("the CRC-32 of ISO-HDLC") {
        test("matches the check value of 123456789") {
            val crc = Crc32()
            val bytes = "123456789".encodeToByteArray()

            crc.update(bytes = bytes, offset = 0, length = bytes.size)

            crc.value shouldBe CHECK_VALUE
        }

        test("is the same when the bytes come in parts") {
            val whole = Crc32()
            val parts = Crc32()
            val bytes = "123456789".encodeToByteArray()

            whole.update(bytes = bytes, offset = 0, length = bytes.size)
            parts.update(bytes = bytes, offset = 0, length = 4)
            parts.update(bytes = bytes, offset = 4, length = bytes.size - 4)

            parts.value shouldBe whole.value
        }
    }
})
