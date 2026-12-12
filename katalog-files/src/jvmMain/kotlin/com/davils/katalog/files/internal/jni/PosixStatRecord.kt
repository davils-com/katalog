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

import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.posix.PosixStat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Instant

internal object PosixStatRecord {
    const val SIZE: Int = 96

    private const val MODE: Int = 0
    private const val USER: Int = 4
    private const val GROUP: Int = 8
    private const val FLAGS: Int = 12
    private const val BYTES: Int = 16
    private const val MODIFIED: Int = 24
    private const val ACCESSED: Int = 40
    private const val CREATED: Int = 56
    private const val DEVICE: Int = 72
    private const val INODE: Int = 80
    private const val LINKS: Int = 88
    private const val HAS_CREATION: Int = 0x1
    private const val TYPE_BITS: Int = 0xF000
    private const val PERMISSION_BITS: Int = 0x1FF

    private val types: Map<Int, FileType> = mapOf(
        0x8000 to FileType.RegularFile,
        0x4000 to FileType.Directory,
        0xA000 to FileType.SymbolicLink,
    )

    fun decode(buffer: ByteBuffer): PosixStat {
        val record = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val mode = record.getInt(MODE)
        val hasCreation = record.getInt(FLAGS) and HAS_CREATION != 0
        return PosixStat(
            type = types[mode and TYPE_BITS] ?: FileType.Other,
            mode = mode and PERMISSION_BITS,
            size = record.getLong(BYTES),
            lastModified = instantAt(record, MODIFIED),
            lastAccess = instantAt(record, ACCESSED),
            creation = instantAt(record, CREATED).takeIf { hasCreation },
            device = record.getLong(DEVICE),
            inode = record.getLong(INODE),
            user = record.getInt(USER),
            group = record.getInt(GROUP),
            linkCount = record.getLong(LINKS),
        )
    }

    private fun instantAt(record: ByteBuffer, offset: Int): Instant = Instant.fromEpochSeconds(
        epochSeconds = record.getLong(offset),
        nanosecondAdjustment = record.getLong(offset + Long.SIZE_BYTES),
    )
}
