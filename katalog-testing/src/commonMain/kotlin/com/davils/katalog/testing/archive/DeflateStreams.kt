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

package com.davils.katalog.testing.archive

import kotlinx.io.bytestring.ByteString

/**
 * Writes raw DEFLATE streams of RFC 1951 for tests, without a compression library, so that they work on every
 * target.
 *
 * The streams are valid but simple: [stored] writes stored blocks, [fixed] one block of the fixed Huffman code that
 * repeats every run of three or more equal bytes with matches of distance one, which compresses runs of zeros into
 * the ratios of a zip bomb.
 *
 * @since 1.0.0
 */
public object DeflateStreams {
    private const val STORED_BLOCK: Int = 65_535
    private const val SHORT_MASK: Int = 0xFFFF
    private const val SHORT_BITS: Int = 16
    private const val MIN_MATCH: Int = 3
    private const val MAX_MATCH: Int = 258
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
    private const val BYTE_MASK: Int = 0xFF

    private val LENGTH_BASE: IntArray = intArrayOf(
        3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227,
        258,
    )
    private val LENGTH_EXTRA: IntArray = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
    )
    private val FIXED_CODES: List<FixedRange> = listOf(
        FixedRange(first = 0, base = MEDIUM_BASE, width = MEDIUM_WIDTH),
        FixedRange(first = FIRST_LONG_LITERAL, base = LONG_BASE, width = LONG_WIDTH),
        FixedRange(first = END_OF_BLOCK, base = 0, width = SHORT_WIDTH),
        FixedRange(first = FIRST_MEDIUM_SYMBOL, base = LATE_BASE, width = MEDIUM_WIDTH),
    )

    /**
     * Writes [data] as stored blocks of at most 65 535 bytes, the last one marked final; an empty [data] gives one
     * empty final block.
     *
     * @param data the bytes to store.
     * @return the DEFLATE stream.
     * @since 1.0.0
     */
    public fun stored(data: ByteString): ByteString {
        val writer = BitWriter()
        val bytes = data.toByteArray()
        val chunks = bytes.toList().chunked(STORED_BLOCK)
        val blocks = chunks.ifEmpty { listOf(emptyList()) }
        blocks.forEachIndexed { index, block ->
            writer.bits(value = (index == blocks.lastIndex).compareTo(false), width = 1)
            writer.bits(value = 0, width = TYPE_WIDTH)
            writer.align()
            writer.bits(value = block.size, width = SHORT_BITS)
            writer.bits(value = block.size xor SHORT_MASK, width = SHORT_BITS)
            writer.raw(block.toByteArray())
        }
        return writer.bytes()
    }

    /**
     * Writes [data] as one block of the fixed Huffman code.
     *
     * @param data the bytes to compress.
     * @param isLast whether the block is marked final; a stream whose block is not final is cut short on purpose.
     * @return the DEFLATE stream.
     * @since 1.0.0
     */
    public fun fixed(data: ByteString, isLast: Boolean = true): ByteString {
        val bytes = data.toByteArray()
        val writer = BitWriter()
        writer.bits(value = isLast.compareTo(false), width = 1)
        writer.bits(value = FIXED_TYPE, width = TYPE_WIDTH)
        var index = 0
        while (index < bytes.size) {
            val run = runAt(bytes, index)
            if (run >= MIN_MATCH) match(writer, run)
            if (run < MIN_MATCH) symbol(writer, bytes[index].toInt() and BYTE_MASK)
            index += run.takeIf { it >= MIN_MATCH } ?: 1
        }
        symbol(writer, END_OF_BLOCK)
        return writer.bytes()
    }

    private fun match(writer: BitWriter, length: Int) {
        val index = LENGTH_BASE.count { base -> base <= length } - 1
        symbol(writer, FIRST_LENGTH + index)
        writer.bits(value = length - LENGTH_BASE[index], width = LENGTH_EXTRA[index])
        writer.code(code = 0, width = DISTANCE_WIDTH)
    }

    private fun symbol(writer: BitWriter, symbol: Int) {
        val range = FIXED_CODES.last { candidate -> candidate.first <= symbol }
        writer.code(code = range.base + symbol - range.first, width = range.width)
    }

    private fun runAt(data: ByteArray, index: Int): Int {
        if (index == 0) return 0
        val previous = data[index - 1]
        var run = 0
        while (run < MAX_MATCH && index + run < data.size && data[index + run] == previous) run++
        return run
    }

    private data class FixedRange(val first: Int, val base: Int, val width: Int)
}
