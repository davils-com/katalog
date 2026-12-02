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

import com.davils.katalog.archive.fixture.BitWriter
import com.davils.katalog.archive.fixture.DeflateFixture
import com.davils.katalog.archive.fixture.corruption
import com.davils.katalog.archive.fixture.hex
import com.davils.katalog.archive.fixture.inflateAll
import com.davils.katalog.archive.fixture.problemOf
import com.davils.katalog.archive.internal.ArchiveException
import com.davils.katalog.archive.internal.Defect
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll

private const val DYNAMIC_SAMPLE: String =
    "edd0d10ec2200c05d05fe9af55da2c4d0acc95febf75a03217dff760c2031438c9bd5a37cec02a0d146f71008b2d8b5bae0419978280" +
        "24ab5892b2803790d53c03d558fa7c8f99635892909097603e625ccc1aaadcfd9bdb95894bb518a7c6cdb7b36a4c2fb4715ee3e3d91c" +
        "31de6ecff083ed6106bb2739ba73315d3c5633b33e73733983d47fd517aafa01"
private const val SAMPLE_WORDS: Int = 120
private const val WORD_STEP: Int = 7
private const val WORD_DRIFT: Int = 3
private const val MAX_SAMPLE: Int = 3_000
private const val RESERVED_TYPE: Int = 3
private const val DYNAMIC_TYPE: Int = 2
private const val COUNT_WIDTH: Int = 5
private const val CODE_COUNT_WIDTH: Int = 4
private const val LENGTH_WIDTH: Int = 3
private const val SHORT_WIDTH: Int = 16
private const val STORED_LENGTH: Int = 5
private const val WRONG_COMPLEMENT: Int = 0x1234
private const val INVALID_LENGTH_SYMBOL: Int = 286
private const val INVALID_DISTANCE_CODE: Int = 30
private const val LETTER_A: Int = 'a'.code
private const val TOO_MANY_LITERALS: Int = 30
private const val MAX_CODE_COUNT: Int = 15
private const val CODE_LENGTH_SYMBOLS: Int = 19
private const val LARGE_RUN: Int = 70_000
private const val SMALL_CHUNK: Int = 7
private const val COPY_PREVIOUS: Int = 16
private const val SHORT_ZEROS: Int = 17
private const val LONG_ZEROS: Int = 18
private const val LONG_ZEROS_CODE: Int = 3
private const val LONG_ZEROS_BASE: Int = 11
private const val LONG_ZEROS_WIDTH: Int = 7
private const val LONGEST_ZERO_RUN: Int = 138
private const val REMAINING_ZERO_RUN: Int = 120

private val CODE_ORDER: IntArray = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

private val words: List<String> = (
    "lorem ipsum dolor sit amet consectetur adipiscing elit sed do eiusmod tempor incididunt ut labore et dolore " +
        "magna aliqua"
    ).split(' ')

private fun sample(): String = (0 until SAMPLE_WORDS).joinToString(
    separator = " ",
) { index -> words[(index * WORD_STEP + index / WORD_DRIFT) % words.size] }

private fun dynamicHeader(literals: Int, distances: Int, codes: Int): BitWriter = BitWriter().apply {
    bits(value = 1, width = 1)
    bits(value = DYNAMIC_TYPE, width = 2)
    bits(value = literals, width = COUNT_WIDTH)
    bits(value = distances, width = COUNT_WIDTH)
    bits(value = codes, width = CODE_COUNT_WIDTH)
}

class InflaterTest : FunSpec({
    context("valid streams") {
        test("inflates stored blocks, an empty one included") {
            inflateAll(DeflateFixture.stored(ByteArray(0))) shouldBe ByteArray(0)
            inflateAll(DeflateFixture.stored("stored".encodeToByteArray())).decodeToString() shouldBe "stored"
        }

        test("inflates stored blocks larger than one block") {
            val data = ByteArray(LARGE_RUN) { index -> index.toByte() }

            inflateAll(DeflateFixture.stored(data), chunk = SMALL_CHUNK * SMALL_CHUNK) shouldBe data
        }

        test("inflates a dynamic block written by zlib") {
            inflateAll(hex(DYNAMIC_SAMPLE)).decodeToString() shouldBe sample()
            inflateAll(hex(DYNAMIC_SAMPLE), chunk = SMALL_CHUNK).decodeToString() shouldBe sample()
        }

        test("inflates fixed blocks with long runs") {
            val data = ByteArray(LARGE_RUN) { 'z'.code.toByte() }

            inflateAll(DeflateFixture.fixed(data)) shouldBe data
        }

        test("round-trips any data through stored and fixed blocks, fed in any chunks") {
            val chunks = Arb.int(1..SMALL_CHUNK * SMALL_CHUNK)
            checkAll(Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte()), chunks) { data, chunk ->
                inflateAll(DeflateFixture.fixed(data), chunk) shouldBe data
                inflateAll(DeflateFixture.stored(data), chunk) shouldBe data
            }
        }

        test("accepts a distance code of a single code of length one") {
            val lengths = IntArray(2)
            lengths[0] = 1
            val input = BitInput()
            input.append(bytes = ByteArray(1), isLast = true)

            Huffman.of(lengths, isIncompleteAllowed = true).decode(input) shouldBe 0
        }
    }

    context("corrupt streams") {
        test("refuses the reserved block type") {
            val writer = BitWriter()
            writer.bits(value = 1, width = 1)
            writer.bits(value = RESERVED_TYPE, width = 2)
            val stream = writer.bytes()

            problemOf { inflateAll(stream) } shouldBe corruption(Defect.InvalidBlockType)
        }

        test("refuses a stored block whose length has no matching complement") {
            val writer = BitWriter()
            writer.bits(value = 1, width = 1)
            writer.bits(value = 0, width = 2)
            writer.align()
            writer.bits(value = STORED_LENGTH, width = SHORT_WIDTH)
            writer.bits(value = WRONG_COMPLEMENT, width = SHORT_WIDTH)
            val stream = writer.bytes()

            problemOf { inflateAll(stream) } shouldBe corruption(Defect.InvalidStoredLength)
        }

        test("refuses a stored block cut short") {
            val stream = DeflateFixture.stored("truncated".encodeToByteArray())

            problemOf { inflateAll(stream.copyOf(stream.size - 2)) } shouldBe corruption(Defect.TruncatedData)
        }

        test("refuses a fixed block cut short") {
            val stream = DeflateFixture.fixed("truncated text".encodeToByteArray())

            problemOf { inflateAll(stream.copyOf(stream.size - 2)) } shouldBe corruption(Defect.TruncatedData)
        }

        test("refuses a match before any output") {
            val writer = DeflateFixture.fixedHeader()
            DeflateFixture.match(writer, length = 3, distanceCode = 0)

            problemOf { inflateAll(writer.bytes()) } shouldBe corruption(Defect.DistanceTooFar)
        }

        test("refuses the length symbols 286 and 287 and the distance codes 30 and 31") {
            val length = DeflateFixture.fixedHeader().also { DeflateFixture.symbol(it, INVALID_LENGTH_SYMBOL) }
            val distance = DeflateFixture.fixedHeader().also { writer ->
                DeflateFixture.literal(writer, LETTER_A)
                DeflateFixture.match(writer, length = 3, distanceCode = INVALID_DISTANCE_CODE)
            }

            problemOf { inflateAll(length.bytes()) } shouldBe corruption(Defect.InvalidSymbol)
            problemOf { inflateAll(distance.bytes()) } shouldBe corruption(Defect.InvalidSymbol)
        }

        test("refuses more literal or distance codes than DEFLATE has") {
            val literals = dynamicHeader(literals = TOO_MANY_LITERALS, distances = 0, codes = 0)
            val distances = dynamicHeader(literals = 0, distances = TOO_MANY_LITERALS + 1, codes = 0)

            problemOf { inflateAll(literals.bytes()) } shouldBe corruption(Defect.InvalidHuffmanCode)
            problemOf { inflateAll(distances.bytes()) } shouldBe corruption(Defect.InvalidHuffmanCode)
        }

        test("refuses an incomplete code of the code lengths") {
            val writer = dynamicHeader(literals = 0, distances = 0, codes = 0)
            writer.bits(value = 1, width = LENGTH_WIDTH)
            repeat(times = 3) { writer.bits(value = 0, width = LENGTH_WIDTH) }

            problemOf { inflateAll(writer.bytes()) } shouldBe corruption(Defect.InvalidHuffmanCode)
        }

        test("refuses an oversubscribed code") {
            val lengths = IntArray(3) { 1 }

            problemOf { Huffman.of(lengths, isIncompleteAllowed = true) } shouldBe corruption(Defect.InvalidHuffmanCode)
        }

        test("refuses a repeat of the previous length at the start and a repeat past the end") {
            val first = codeLengthStream { writer -> writer.code(code = 1, width = 2) }
            val past = codeLengthStream { writer ->
                repeat(MAX_CODE_COUNT * 2) {
                    zeros(writer, LONGEST_ZERO_RUN)
                }
            }

            problemOf { inflateAll(first) } shouldBe corruption(Defect.InvalidHuffmanCode)
            problemOf { inflateAll(past) } shouldBe corruption(Defect.InvalidHuffmanCode)
        }

        test("refuses code lengths without an end of block") {
            val stream = codeLengthStream { writer ->
                zeros(writer, LONGEST_ZERO_RUN)
                zeros(writer, REMAINING_ZERO_RUN)
            }

            problemOf { inflateAll(stream) } shouldBe corruption(Defect.InvalidHuffmanCode)
        }

        test("never fails with anything but a defect of the archive on random input") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_SAMPLE), Arb.byte())) { garbage ->
                val failure = runCatching { inflateAll(garbage) }.exceptionOrNull()
                failure?.shouldBeInstanceOf<ArchiveException>()
            }
        }
    }
})

private fun codeLengthStream(lengths: (BitWriter) -> Unit): ByteArray {
    val writer = dynamicHeader(literals = 0, distances = 0, codes = CODE_LENGTH_SYMBOLS - 4)
    val codeLengths = IntArray(CODE_LENGTH_SYMBOLS)
    listOf(COPY_PREVIOUS, SHORT_ZEROS, LONG_ZEROS, 0).forEach { symbol -> codeLengths[symbol] = 2 }
    CODE_ORDER.forEach { symbol -> writer.bits(value = codeLengths[symbol], width = LENGTH_WIDTH) }
    lengths(writer)
    return writer.bytes()
}

private fun zeros(writer: BitWriter, count: Int) {
    writer.code(code = LONG_ZEROS_CODE, width = 2)
    writer.bits(value = count - LONG_ZEROS_BASE, width = LONG_ZEROS_WIDTH)
}
