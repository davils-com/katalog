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

import kotlinx.io.bytestring.ByteStringBuilder

internal class BitWriter {
    private val output: ByteStringBuilder = ByteStringBuilder()
    private var pending: Int = 0
    private var count: Int = 0

    fun bits(value: Int, width: Int): BitWriter {
        repeat(width) { index ->
            pending = pending or (value ushr index and 1 shl count)
            count++
            if (count == Byte.SIZE_BITS) flush()
        }
        return this
    }

    fun code(code: Int, width: Int): BitWriter {
        repeat(width) { index -> bits(value = code ushr width - 1 - index and 1, width = 1) }
        return this
    }

    fun align(): BitWriter {
        if (count > 0) flush()
        return this
    }

    fun bytes(): ByteArray {
        align()
        return output.toByteString().toByteArray()
    }

    private fun flush() {
        output.append(pending.toByte())
        pending = 0
        count = 0
    }
}
