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

import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.corrupt

internal class Huffman private constructor(
    private val counts: IntArray,
    private val symbols: IntArray,
    private val fast: IntArray,
) {
    fun decode(input: BitInput): Int {
        val entry = fast[input.peek(FAST_BITS)]
        val width = entry and WIDTH_MASK
        val isFast = width in 1..input.bitCount
        if (isFast) input.drop(width)
        return when (isFast) {
            true -> entry ushr SYMBOL_SHIFT
            false -> slow(input)
        }
    }

    private fun slow(input: BitInput): Int {
        var code = 0
        var first = 0
        var index = 0
        for (length in 1..MAX_BITS) {
            code = code or input.take(1)
            val count = counts[length]
            if (code - first < count) return symbols[index + code - first]
            index += count
            first = first + count shl 1
            code = code shl 1
        }
        corrupt(Defect.InvalidHuffmanCode)
    }

    companion object {
        const val MAX_BITS: Int = 15
        private const val FAST_BITS: Int = 9
        private const val FAST_SIZE: Int = 1 shl FAST_BITS
        private const val WIDTH_MASK: Int = 0xF
        private const val SYMBOL_SHIFT: Int = 4

        fun of(lengths: IntArray, isIncompleteAllowed: Boolean): Huffman {
            val counts = IntArray(MAX_BITS + 1)
            lengths.forEach { length -> counts[length]++ }
            counts[0] = 0
            var left = 1
            for (length in 1..MAX_BITS) {
                left = (left shl 1) - counts[length]
                if (left < 0) corrupt(Defect.InvalidHuffmanCode)
            }
            val longest = (MAX_BITS downTo 1).firstOrNull { length -> counts[length] > 0 } ?: 0
            if (left > 0 && !(isIncompleteAllowed && longest <= 1)) corrupt(Defect.InvalidHuffmanCode)
            return Huffman(counts = counts, symbols = sorted(lengths, counts), fast = fastTable(lengths, counts))
        }

        private fun sorted(lengths: IntArray, counts: IntArray): IntArray {
            val offsets = IntArray(MAX_BITS + 2)
            for (length in 1..MAX_BITS) offsets[length + 1] = offsets[length] + counts[length]
            val symbols = IntArray(lengths.size)
            lengths.forEachIndexed { symbol, length ->
                if (length > 0) symbols[offsets[length]++] = symbol
            }
            return symbols
        }

        private fun fastTable(lengths: IntArray, counts: IntArray): IntArray {
            val next = IntArray(MAX_BITS + 1)
            var code = 0
            for (length in 1..MAX_BITS) {
                code = code + counts[length - 1] shl 1
                next[length] = code
            }
            val table = IntArray(FAST_SIZE)
            lengths.forEachIndexed { symbol, length ->
                val assigned = next[length]++
                if (length in 1..FAST_BITS) {
                    fill(
                        table = table,
                        start = reversed(assigned, length),
                        length = length,
                        symbol = symbol,
                    )
                }
            }
            return table
        }

        private fun fill(table: IntArray, start: Int, length: Int, symbol: Int) {
            val entry = symbol shl SYMBOL_SHIFT or length
            var index = start
            while (index < FAST_SIZE) {
                table[index] = entry
                index += 1 shl length
            }
        }

        private fun reversed(code: Int, length: Int): Int {
            var reversed = 0
            var remaining = code
            repeat(length) {
                reversed = reversed shl 1 or (remaining and 1)
                remaining = remaining ushr 1
            }
            return reversed
        }
    }
}
