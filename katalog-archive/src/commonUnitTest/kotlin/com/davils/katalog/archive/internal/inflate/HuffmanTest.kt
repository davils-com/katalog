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

import com.davils.katalog.archive.fixture.corruption
import com.davils.katalog.archive.fixture.problemOf
import com.davils.katalog.archive.internal.Defect
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SYMBOLS: Int = 4

private fun inputOf(vararg bytes: Byte): BitInput = BitInput().also { input ->
    input.append(bytes = bytes, isLast = true)
}

class HuffmanTest : FunSpec({
    context("an incomplete code") {
        test("is refused when its longest code is longer than one bit, even where incomplete codes are allowed") {
            val lengths = IntArray(SYMBOLS)
            lengths[0] = 2

            problemOf { Huffman.of(lengths, isIncompleteAllowed = true) } shouldBe
                corruption(Defect.InvalidHuffmanCode)
        }

        test("decodes no symbol at all when it is empty") {
            val empty = Huffman.of(IntArray(SYMBOLS), isIncompleteAllowed = true)

            problemOf { empty.decode(inputOf(0, 0)) } shouldBe corruption(Defect.InvalidHuffmanCode)
        }
    }

    context("a complete code") {
        test("decodes codes longer than the fast table bit by bit") {
            val lengths = IntArray(Huffman.MAX_BITS + 1) { index -> minOf(a = index + 1, b = Huffman.MAX_BITS) }
            val code = Huffman.of(lengths, isIncompleteAllowed = false)

            code.decode(inputOf(-1, -1)) shouldBe Huffman.MAX_BITS
        }
    }
})
