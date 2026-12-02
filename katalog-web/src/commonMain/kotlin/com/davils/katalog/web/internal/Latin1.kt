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

package com.davils.katalog.web.internal

private const val BYTE_MASK: Int = 0xFF

internal object Latin1 {
    fun encoded(bytes: ByteArray, from: Int, until: Int): String = buildString(capacity = until - from) {
        for (index in from..<until) append((bytes[index].toInt() and BYTE_MASK).toChar())
    }

    fun decoded(text: String): ByteArray? {
        val isLatin1 = text.all { character -> character.code <= BYTE_MASK }
        return ByteArray(text.length) { index -> text[index].code.toByte() }.takeIf { isLatin1 }
    }
}
