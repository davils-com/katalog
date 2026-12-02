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

package com.davils.katalog.core.internal.grammar

private const val SUPPLEMENTARY_BASE: Int = 0x10000
private const val HIGH_SHIFT: Int = 10
private const val HIGH_BASE: Int = 0xD800
private const val LOW_BASE: Int = 0xDC00

internal object CodePoints {
    fun at(text: String, index: Int): Int {
        val high = text[index]
        val low = text.getOrNull(index + 1)
        val isPair = high.isHighSurrogate() && low != null && low.isLowSurrogate()
        if (!isPair) return high.code
        return SUPPLEMENTARY_BASE + (high.code - HIGH_BASE shl HIGH_SHIFT) + (low.code - LOW_BASE)
    }

    fun width(codePoint: Int): Int = 2.takeIf { codePoint >= SUPPLEMENTARY_BASE } ?: 1

    fun text(codePoint: Int): String {
        if (codePoint < SUPPLEMENTARY_BASE) return codePoint.toChar().toString()
        val offset = codePoint - SUPPLEMENTARY_BASE
        val high = (HIGH_BASE + (offset shr HIGH_SHIFT)).toChar()
        val low = (LOW_BASE + (offset and (1 shl HIGH_SHIFT) - 1)).toChar()
        return charArrayOf(high, low).concatToString()
    }
}
