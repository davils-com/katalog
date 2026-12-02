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

package com.davils.katalog.local.internal.windows

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class WideText private constructor(val buffer: ByteBuffer, val length: Int) {
    companion object {
        fun of(text: String): WideText {
            val buffer = ByteBuffer.allocateDirect(maxOf(a = text.length * Char.SIZE_BYTES, b = Char.SIZE_BYTES))
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            text.forEachIndexed { index, character -> buffer.putChar(index * Char.SIZE_BYTES, character) }
            return WideText(buffer, text.length)
        }

        fun decode(view: ByteBuffer, offset: Int, characters: Int): String {
            val ordered = view.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            return String(CharArray(characters) { index -> ordered.getChar(offset + index * Char.SIZE_BYTES) })
        }
    }
}
