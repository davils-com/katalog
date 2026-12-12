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

internal object FsEventsRecords {
    const val HEADER: Int = 16
    const val ALIGNMENT: Int = 8
    private const val PATH_LENGTH: Int = 4

    fun read(buffer: ByteBuffer, length: Int): List<FsEventsRecord>? {
        val bounded = minOf(a = length, b = buffer.capacity())
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val records = ArrayList<FsEventsRecord>()
        var position = 0
        var record = recordAt(view, bounded, position)
        while (record != null) {
            records.add(record.first)
            position = record.second
            record = recordAt(view, bounded, position)
        }
        return records.takeIf { position >= bounded }
    }

    fun aligned(size: Int): Int = (size + ALIGNMENT - 1) / ALIGNMENT * ALIGNMENT

    private fun recordAt(view: ByteBuffer, length: Int, position: Int): Pair<FsEventsRecord, Int>? {
        if (position.toLong() + HEADER > length) return null
        return recordWithin(view, length, position)
    }

    private fun recordWithin(view: ByteBuffer, length: Int, position: Int): Pair<FsEventsRecord, Int>? {
        val pathLength = view.getInt(position + PATH_LENGTH)
        val end = position.toLong() + HEADER + pathLength
        if (pathLength < 0 || end > length) return null
        val bytes = ByteArray(pathLength)
        view.get(position + HEADER, bytes)
        val record = FsEventsRecord(flags = view.getInt(position), path = bytes.decodeToString())
        return record to position + aligned(HEADER + pathLength)
    }
}
