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

import com.davils.kore.core.failure.isolated

internal object NameDecoding {
    private const val BYTE_MASK: Int = 0xFF
    private const val ASCII_SIZE: Int = 128

    private const val CP437_HIGH: String =
        "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒáíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀" +
            "αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■\u00A0"

    private val CP437: String = (0 until ASCII_SIZE).joinToString(separator = "") { code -> code.toChar().toString() } +
        CP437_HIGH

    fun decode(bytes: ByteArray, isUtf8: Boolean): DecodedName = when (isUtf8) {
        true -> utf8(bytes)
        false -> DecodedName(text = cp437(bytes), isValid = true)
    }

    private fun utf8(bytes: ByteArray): DecodedName {
        val strict = isolated { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
        return DecodedName(text = strict ?: bytes.decodeToString(), isValid = strict != null)
    }

    private fun cp437(bytes: ByteArray): String {
        val text = StringBuilder(bytes.size)
        bytes.forEach { byte -> text.append(CP437[byte.toInt() and BYTE_MASK]) }
        return text.toString()
    }
}
