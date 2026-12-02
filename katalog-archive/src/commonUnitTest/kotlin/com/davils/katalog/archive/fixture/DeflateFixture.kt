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

package com.davils.katalog.archive.fixture

import com.davils.katalog.testing.archive.DeflateStreams
import kotlinx.io.bytestring.ByteString

private const val END_OF_BLOCK: Int = 256
private const val FIRST_LENGTH: Int = 257
private const val FIRST_LONG_LITERAL: Int = 144
private const val FIRST_MEDIUM_SYMBOL: Int = 280
private const val MEDIUM_BASE: Int = 0x30
private const val LONG_BASE: Int = 0x190
private const val LATE_BASE: Int = 0xC0
private const val MEDIUM_WIDTH: Int = 8
private const val LONG_WIDTH: Int = 9
private const val SHORT_WIDTH: Int = 7
private const val DISTANCE_WIDTH: Int = 5
private const val FIXED_TYPE: Int = 1
private const val TYPE_WIDTH: Int = 2

private val LENGTH_BASE: IntArray = intArrayOf(
    3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258,
)
private val LENGTH_EXTRA: IntArray = intArrayOf(
    0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
)

internal fun Boolean.toBit(): Int = compareTo(false)

internal object DeflateFixture {
    private val FIXED_CODES: List<FixedRange> = listOf(
        FixedRange(first = 0, base = MEDIUM_BASE, width = MEDIUM_WIDTH),
        FixedRange(first = FIRST_LONG_LITERAL, base = LONG_BASE, width = LONG_WIDTH),
        FixedRange(first = END_OF_BLOCK, base = 0, width = SHORT_WIDTH),
        FixedRange(first = FIRST_MEDIUM_SYMBOL, base = LATE_BASE, width = MEDIUM_WIDTH),
    )

    fun stored(data: ByteArray): ByteArray = DeflateStreams.stored(ByteString(data)).toByteArray()

    fun fixed(data: ByteArray, isLast: Boolean = true): ByteArray =
        DeflateStreams.fixed(ByteString(data), isLast).toByteArray()

    fun fixedHeader(isLast: Boolean = true): BitWriter = BitWriter().apply {
        bits(value = isLast.toBit(), width = 1)
        bits(value = FIXED_TYPE, width = TYPE_WIDTH)
    }

    fun literal(writer: BitWriter, value: Int) {
        symbol(writer, value)
    }

    fun match(writer: BitWriter, length: Int, distanceCode: Int, distanceExtra: Int = 0, extraWidth: Int = 0) {
        val index = LENGTH_BASE.indexOfLast { base -> base <= length }
        symbol(writer, FIRST_LENGTH + index)
        writer.bits(value = length - LENGTH_BASE[index], width = LENGTH_EXTRA[index])
        writer.code(code = distanceCode, width = DISTANCE_WIDTH)
        writer.bits(value = distanceExtra, width = extraWidth)
    }

    fun symbol(writer: BitWriter, symbol: Int) {
        val range = FIXED_CODES.last { candidate -> candidate.first <= symbol }
        writer.code(code = range.base + symbol - range.first, width = range.width)
    }

    private data class FixedRange(val first: Int, val base: Int, val width: Int)
}
