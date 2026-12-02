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
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.corrupt

internal object ZipReader {
    suspend fun index(source: ZipSource, limits: ReadLimits): ZipIndex {
        val location = CentralLocator.locate(source, limits)
        val directory = source.bytes(offset = location.start, length = location.size.toInt())
        val records = CentralDirectory.parse(directory, location.count)
        val builder = IndexBuilder(limits)
        val spans = records.map { record ->
            val dataOffset = LocalHeaders.dataOffsetOf(source = source, record = record, location = location)
            builder.offer(record = record, dataOffset = dataOffset)
            record.headerOffset + location.prepended to dataOffset + record.compressedSize
        }
        val ordered = spans.sortedBy { (start, _) -> start }
        ordered.zipWithNext().forEach { (before, after) ->
            if (after.first < before.second) corrupt(Defect.OverlappingEntries)
        }
        return builder.build(sourceSize = source.size, prepended = location.prepended)
    }
}
