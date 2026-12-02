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

internal class BitInput {
    private var buffer: ByteArray = ByteArray(0)
    private var position: Int = 0
    private var bits: Long = 0L

    var bitCount: Int = 0
        private set

    var isFinished: Boolean = false
        private set

    val available: Int get() = buffer.size - position

    val unconsumed: Int get() = available + bitCount / Byte.SIZE_BITS

    fun append(bytes: ByteArray, isLast: Boolean) {
        buffer = buffer.copyOfRange(fromIndex = position, toIndex = buffer.size) + bytes
        position = 0
        isFinished = isLast
    }

    fun take(width: Int): Int {
        fill()
        if (bitCount < width) corrupt(Defect.TruncatedData)
        val value = (bits and maskOf(width)).toInt()
        drop(width)
        return value
    }

    fun peek(width: Int): Int {
        fill()
        return (bits and maskOf(width)).toInt()
    }

    fun drop(width: Int) {
        bits = bits ushr width
        bitCount -= width
    }

    fun alignToByte() {
        drop(bitCount % Byte.SIZE_BITS)
    }

    fun copyTo(target: ByteArray, offset: Int, length: Int): Int {
        var copied = 0
        while (copied < length && bitCount >= Byte.SIZE_BITS) {
            target[offset + copied] = bits.toByte()
            drop(Byte.SIZE_BITS)
            copied++
        }
        val direct = minOf(a = length - copied, b = available)
        buffer.copyInto(
            destination = target,
            destinationOffset = offset + copied,
            startIndex = position,
            endIndex = position + direct,
        )
        position += direct
        return copied + direct
    }

    private fun fill() {
        while (bitCount <= MAX_FILLED_BITS && position < buffer.size) {
            bits = bits or (buffer[position].toLong() and BYTE_MASK shl bitCount)
            position++
            bitCount += Byte.SIZE_BITS
        }
    }

    private fun maskOf(width: Int): Long = (1L shl width) - 1L

    private companion object {
        private const val MAX_FILLED_BITS: Int = 56
        private const val BYTE_MASK: Long = 0xFFL
    }
}
