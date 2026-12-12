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

package com.davils.katalog.files.internal.jni

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object DirectBytes {
    fun allocated(size: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(size)
        return buffer.order(ByteOrder.LITTLE_ENDIAN)
    }

    fun of(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): ByteBuffer {
        val buffer = allocated(length)
        buffer.put(0, bytes, offset, length)
        return buffer
    }

    fun copied(buffer: ByteBuffer, target: ByteArray, offset: Int, length: Int) {
        buffer.get(0, target, offset, length)
    }

    fun bytesOf(buffer: ByteBuffer, length: Int): ByteArray {
        val bytes = ByteArray(length)
        buffer.get(0, bytes)
        return bytes
    }
}
