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

internal class Inflater {
    val input: BitInput = BitInput()
    private val window: ByteArray = ByteArray(WINDOW_SIZE)
    private var windowPosition: Int = 0
    private var history: Int = 0
    private var stage: Stage = Stage.Header
    private var isLastBlock: Boolean = false
    private var storedRemaining: Int = 0
    private var copyLength: Int = 0
    private var copyDistance: Int = 0
    private val fixedLiterals: Huffman = Huffman.of(FIXED_LITERAL_LENGTHS, isIncompleteAllowed = false)
    private val fixedDistances: Huffman = Huffman.of(FIXED_DISTANCE_LENGTHS, isIncompleteAllowed = false)
    private var literals: Huffman = fixedLiterals
    private var distances: Huffman = fixedDistances
    private val blockTypes: List<() -> Unit> = listOf(::beginStored, ::beginFixed, ::beginDynamic, ::reserved)

    var isFinished: Boolean = false
        private set

    val isStarved: Boolean
        get() = copyLength == 0 && !input.isFinished && input.available < LOOKAHEAD

    fun inflate(output: ByteArray, offset: Int, length: Int): Int {
        var written = 0
        while (written < length && !isFinished && !isStarved) {
            written += step(output = output, offset = offset + written, length = length - written)
        }
        return written
    }

    private fun step(output: ByteArray, offset: Int, length: Int): Int = when (stage) {
        Stage.Header -> header()
        Stage.Stored -> stored(output = output, offset = offset, length = length)
        Stage.Codes -> codes(output = output, offset = offset, length = length)
    }

    private fun header(): Int {
        isLastBlock = input.take(1) == 1
        val type = input.take(2)
        blockTypes[type]()
        return 0
    }

    private fun reserved() {
        corrupt(Defect.InvalidBlockType)
    }

    private fun beginStored() {
        input.alignToByte()
        val length = input.take(Short.SIZE_BITS)
        val complement = input.take(Short.SIZE_BITS)
        if (length xor complement != SHORT_MASK) corrupt(Defect.InvalidStoredLength)
        storedRemaining = length
        stage = Stage.Stored
    }

    private fun beginFixed() {
        literals = fixedLiterals
        distances = fixedDistances
        stage = Stage.Codes
    }

    private fun beginDynamic() {
        val literalCount = input.take(COUNT_BITS) + FIRST_LENGTH_SYMBOL
        val distanceCount = input.take(COUNT_BITS) + 1
        val codeCount = input.take(CODE_COUNT_BITS) + MIN_CODE_COUNT
        if (literalCount > MAX_LITERALS || distanceCount > MAX_DISTANCES) corrupt(Defect.InvalidHuffmanCode)
        val codeLengths = IntArray(CODE_ORDER.size)
        repeat(codeCount) { index -> codeLengths[CODE_ORDER[index]] = input.take(CODE_LENGTH_BITS) }
        val lengthCode = Huffman.of(codeLengths, isIncompleteAllowed = false)
        val lengths = IntArray(literalCount + distanceCount)
        var index = 0
        while (index < lengths.size) index = readLength(code = lengthCode, lengths = lengths, index = index)
        if (lengths[END_OF_BLOCK] == 0) corrupt(Defect.InvalidHuffmanCode)
        literals = Huffman.of(lengths.copyOfRange(fromIndex = 0, toIndex = literalCount), isIncompleteAllowed = true)
        distances = Huffman.of(
            lengths.copyOfRange(fromIndex = literalCount, toIndex = lengths.size),
            isIncompleteAllowed = true,
        )
        stage = Stage.Codes
    }

    private fun readLength(code: Huffman, lengths: IntArray, index: Int): Int {
        val symbol = code.decode(input)
        if (symbol < COPY_PREVIOUS) {
            lengths[index] = symbol
            return index + 1
        }
        val repeat = symbol - COPY_PREVIOUS
        if (symbol == COPY_PREVIOUS && index == 0) corrupt(Defect.InvalidHuffmanCode)
        val value = when (symbol == COPY_PREVIOUS) {
            true -> lengths[index - 1]
            false -> 0
        }
        val count = REPEAT_BASE[repeat] + input.take(REPEAT_BITS[repeat])
        if (count > lengths.size - index) corrupt(Defect.InvalidHuffmanCode)
        lengths.fill(element = value, fromIndex = index, toIndex = index + count)
        return index + count
    }

    private fun stored(output: ByteArray, offset: Int, length: Int): Int {
        val wanted = minOf(a = length, b = storedRemaining)
        val copied = input.copyTo(target = output, offset = offset, length = wanted)
        if (copied < wanted && input.isFinished) corrupt(Defect.TruncatedData)
        remember(output = output, offset = offset, count = copied)
        storedRemaining -= copied
        if (storedRemaining == 0) endBlock()
        return copied
    }

    private fun codes(output: ByteArray, offset: Int, length: Int): Int = when (copyLength > 0) {
        true -> copy(output = output, offset = offset, length = length)
        false -> symbol(output = output, offset = offset, length = length)
    }

    private fun symbol(output: ByteArray, offset: Int, length: Int): Int {
        val symbol = literals.decode(input)
        if (symbol == END_OF_BLOCK) return endBlock()
        return when (symbol < END_OF_BLOCK) {
            true -> literal(output = output, offset = offset, value = symbol)
            false -> match(symbol = symbol, output = output, offset = offset, length = length)
        }
    }

    private fun literal(output: ByteArray, offset: Int, value: Int): Int {
        output[offset] = value.toByte()
        remember(output = output, offset = offset, count = 1)
        return 1
    }

    private fun match(symbol: Int, output: ByteArray, offset: Int, length: Int): Int {
        val lengthIndex = symbol - FIRST_LENGTH_SYMBOL
        if (lengthIndex >= LENGTH_BASE.size) corrupt(Defect.InvalidSymbol)
        copyLength = LENGTH_BASE[lengthIndex] + input.take(LENGTH_EXTRA[lengthIndex])
        val distanceIndex = distances.decode(input)
        if (distanceIndex >= DISTANCE_BASE.size) corrupt(Defect.InvalidSymbol)
        copyDistance = DISTANCE_BASE[distanceIndex] + input.take(DISTANCE_EXTRA[distanceIndex])
        if (copyDistance > history) corrupt(Defect.DistanceTooFar)
        return copy(output = output, offset = offset, length = length)
    }

    private fun copy(output: ByteArray, offset: Int, length: Int): Int {
        val count = minOf(a = copyLength, b = length)
        for (index in offset until offset + count) {
            val value = window[windowPosition - copyDistance and WINDOW_MASK]
            output[index] = value
            window[windowPosition] = value
            windowPosition = windowPosition + 1 and WINDOW_MASK
        }
        history = minOf(a = history + count, b = WINDOW_SIZE)
        copyLength -= count
        return count
    }

    private fun remember(output: ByteArray, offset: Int, count: Int) {
        for (index in offset until offset + count) {
            window[windowPosition] = output[index]
            windowPosition = windowPosition + 1 and WINDOW_MASK
        }
        history = minOf(a = history + count, b = WINDOW_SIZE)
    }

    private fun endBlock(): Int {
        isFinished = isLastBlock
        stage = Stage.Header
        return 0
    }

    private enum class Stage {
        Header,
        Stored,
        Codes,
    }

    private companion object {
        private const val WINDOW_SIZE: Int = 32_768
        private const val WINDOW_MASK: Int = WINDOW_SIZE - 1
        private const val LOOKAHEAD: Int = 1_024
        private const val SHORT_MASK: Int = 0xFFFF
        private const val END_OF_BLOCK: Int = 256
        private const val FIRST_LENGTH_SYMBOL: Int = 257
        private const val MAX_LITERALS: Int = 286
        private const val MAX_DISTANCES: Int = 30
        private const val COUNT_BITS: Int = 5
        private const val CODE_COUNT_BITS: Int = 4
        private const val MIN_CODE_COUNT: Int = 4
        private const val CODE_LENGTH_BITS: Int = 3
        private const val COPY_PREVIOUS: Int = 16
        private const val FIXED_LITERALS: Int = 288
        private const val FIXED_DISTANCES: Int = 32
        private const val FIXED_SHORT: Int = 7
        private const val FIXED_MEDIUM: Int = 8
        private const val FIXED_LONG: Int = 9
        private const val FIXED_DISTANCE_LENGTH: Int = 5
        private const val FIRST_LONG_LITERAL: Int = 144
        private const val FIRST_MEDIUM_SYMBOL: Int = 280

        private val CODE_ORDER: IntArray = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)
        private val REPEAT_BASE: IntArray = intArrayOf(3, 3, 11)
        private val REPEAT_BITS: IntArray = intArrayOf(2, 3, 7)
        private val LENGTH_BASE: IntArray = intArrayOf(
            3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195,
            227, 258,
        )
        private val LENGTH_EXTRA: IntArray = intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
        )
        private val DISTANCE_BASE: IntArray = intArrayOf(
            1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073,
            4097, 6145, 8193, 12_289, 16_385, 24_577,
        )
        private val DISTANCE_EXTRA: IntArray = intArrayOf(
            0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13,
        )
        private val FIXED_LITERAL_LENGTHS: IntArray = IntArray(FIXED_LITERALS) { FIXED_MEDIUM }.also { lengths ->
            lengths.fill(element = FIXED_LONG, fromIndex = FIRST_LONG_LITERAL, toIndex = END_OF_BLOCK)
            lengths.fill(element = FIXED_SHORT, fromIndex = END_OF_BLOCK, toIndex = FIRST_MEDIUM_SYMBOL)
        }
        private val FIXED_DISTANCE_LENGTHS: IntArray = IntArray(FIXED_DISTANCES) { FIXED_DISTANCE_LENGTH }
    }
}
