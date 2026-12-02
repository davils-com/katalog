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

import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.corrupt

internal class ZipSource(val size: Long, private val reader: RangedSource) {
    init {
        require(size >= 0L) { "The size of an archive cannot be negative" }
    }

    suspend fun bytes(offset: Long, length: Int): ByteArray {
        val isInside = offset >= 0L && length <= size - offset
        if (!isInside) corrupt(Defect.EntryOutOfBounds)
        val read = reader.read(offset = offset, length = length)
        if (read.size != length) corrupt(Defect.UnexpectedReadLength)
        return read.toByteArray()
    }
}
