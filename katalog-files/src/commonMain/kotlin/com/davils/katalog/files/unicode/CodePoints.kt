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

package com.davils.katalog.files.unicode

private const val SUPPLEMENTARY_BASE: Int = 0x10000
private const val SURROGATE_SHIFT: Int = 10
private const val LOW_SURROGATE_MASK: Int = 0x3FF
private const val HIGH_SURROGATE_BASE: Int = 0xD800
private const val LOW_SURROGATE_BASE: Int = 0xDC00
private const val GROWTH_FACTOR: Int = 2

internal class CodePoints(capacity: Int) {
    private var values: IntArray = IntArray(maxOf(a = 1, b = capacity))

    var size: Int = 0
        private set

    operator fun get(index: Int): Int = values[index]

    operator fun set(index: Int, codePoint: Int) {
        values[index] = codePoint
    }

    fun add(codePoint: Int) {
        val isFull = size == values.size
        if (isFull) values = values.copyOf(values.size * GROWTH_FACTOR)
        values[size] = codePoint
        size += 1
    }

    fun addAll(codePoints: IntArray) {
        codePoints.forEach { codePoint -> add(codePoint) }
    }

    fun truncate(length: Int) {
        size = length
    }

    fun toText(): String {
        val builder = StringBuilder(size)
        for (index in 0 until size) {
            appendCodePoint(builder, values[index])
        }
        return builder.toString()
    }

    private fun appendCodePoint(builder: StringBuilder, codePoint: Int) {
        val offset = codePoint - SUPPLEMENTARY_BASE
        if (offset < 0) {
            builder.append(codePoint.toChar())
            return
        }
        builder.append((HIGH_SURROGATE_BASE + (offset shr SURROGATE_SHIFT)).toChar())
        builder.append((LOW_SURROGATE_BASE + (offset and LOW_SURROGATE_MASK)).toChar())
    }
}
