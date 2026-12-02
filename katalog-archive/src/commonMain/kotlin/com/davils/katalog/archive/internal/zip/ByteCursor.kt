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

package com.davils.katalog.archive.internal.zip

import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.corrupt

internal class ByteCursor(private val bytes: ByteArray, private val defect: Defect) {
    private var position: Int = 0

    val remaining: Int get() = bytes.size - position

    fun u8(): Int {
        ensure(1)
        return bytes[position++].toInt() and BYTE_MASK
    }

    fun u16(): Int = u8() or (u8() shl Byte.SIZE_BITS)

    fun i32(): Int = u16() or (u16() shl Short.SIZE_BITS)

    fun u32(): Long = i32().toLong() and INT_MASK

    fun u64(): Long = u32() or (u32() shl Int.SIZE_BITS)

    fun skip(count: Int) {
        ensure(count)
        position += count
    }

    fun bytes(count: Int): ByteArray {
        ensure(count)
        val taken = bytes.copyOfRange(fromIndex = position, toIndex = position + count)
        position += count
        return taken
    }

    private fun ensure(count: Int) {
        if (count > remaining) corrupt(defect)
    }

    private companion object {
        private const val BYTE_MASK: Int = 0xFF
        private const val INT_MASK: Long = 0xFFFF_FFFFL
    }
}
