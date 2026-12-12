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

private const val CURRENT: String = "."
private const val PARENT: String = ".."
private const val TERMINATOR: Byte = 0

internal object ListingRecords {
    fun names(buffer: ByteBuffer, length: Int): List<String> {
        val bytes = DirectBytes.bytesOf(buffer, length)
        val names = ArrayList<String>()
        var start = 0
        bytes.forEachIndexed { index, byte ->
            if (byte == TERMINATOR) {
                names.add(bytes.decodeToString(startIndex = start, endIndex = index))
                start = index + 1
            }
        }
        return names.filter { name -> name != CURRENT && name != PARENT }
    }
}
