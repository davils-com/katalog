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

internal class Crc32 {
    private var state: Int = INITIAL

    val value: Int get() = state.inv()

    fun update(bytes: ByteArray, offset: Int, length: Int) {
        var crc = state
        for (index in offset until offset + length) {
            crc = TABLE[crc xor bytes[index].toInt() and BYTE_MASK] xor (crc ushr Byte.SIZE_BITS)
        }
        state = crc
    }

    private companion object {
        private const val INITIAL: Int = -1
        private const val POLYNOMIAL: Int = -0x12477ce0
        private const val BYTE_MASK: Int = 0xFF
        private const val TABLE_SIZE: Int = 256

        private val TABLE: IntArray = IntArray(TABLE_SIZE) { index ->
            var crc = index
            repeat(Byte.SIZE_BITS) { crc = crc ushr 1 xor (POLYNOMIAL and -(crc and 1)) }
            crc
        }
    }
}
