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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError

private const val LINE_FEED: Char = '\n'
private const val CARRIAGE_RETURN: Char = '\r'

internal object Texts {
    fun decoded(bytes: ByteArray): Raw<String> {
        val text = bytes.decodeToString()
        val isExact = text.encodeToByteArray().contentEquals(bytes)
        return Raw.Ok(text).takeIf { isExact } ?: FileError.MalformedText.failed()
    }

    fun encoded(text: String): Raw<ByteArray> {
        val bytes = text.encodeToByteArray()
        val isExact = bytes.decodeToString() == text
        return Raw.Ok(bytes).takeIf { isExact } ?: FileError.MalformedText.failed()
    }

    fun lines(text: String): List<String> {
        val lines = ArrayList<String>()
        var start = 0
        var index = 0
        while (index < text.length) {
            val character = text[index]
            val isBreak = character == LINE_FEED || character == CARRIAGE_RETURN
            val isPair = character == CARRIAGE_RETURN && text.getOrNull(index + 1) == LINE_FEED
            if (isBreak) lines.add(text.substring(startIndex = start, endIndex = index))
            index += 2.takeIf { isPair } ?: 1
            if (isBreak) start = index
        }
        if (start < text.length) lines.add(text.substring(start))
        return lines
    }
}
