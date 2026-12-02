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

package com.davils.katalog.archive.fixture

import com.davils.katalog.archive.internal.inflate.Inflater
import kotlinx.io.bytestring.ByteStringBuilder

private const val BUFFER_SIZE: Int = 4_096
private const val HEX_RADIX: Int = 16

internal fun inflateAll(stream: ByteArray, chunk: Int = maxOf(a = stream.size, b = 1)): ByteArray {
    val inflater = Inflater()
    val output = ByteStringBuilder()
    val buffer = ByteArray(BUFFER_SIZE)
    var fed = 0
    while (!inflater.isFinished) {
        if (inflater.isStarved) {
            val end = minOf(a = fed + chunk, b = stream.size)
            inflater.input.append(
                bytes = stream.copyOfRange(fromIndex = fed, toIndex = end),
                isLast = end == stream.size,
            )
            fed = end
        }
        val written = inflater.inflate(output = buffer, offset = 0, length = buffer.size)
        output.append(buffer, startIndex = 0, endIndex = written)
    }
    val inflated = output.toByteString()
    return inflated.toByteArray()
}

internal fun hex(text: String): ByteArray {
    val pairs = text.chunked(2)
    return ByteArray(pairs.size) { index -> pairs[index].toInt(radix = HEX_RADIX).toByte() }
}
