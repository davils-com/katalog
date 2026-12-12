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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import kotlin.time.Instant

private const val REGULAR: Int = 0x81A4
private const val DIRECTORY: Int = 0x41ED
private const val LINK: Int = 0xA1FF
private const val SOCKET: Int = 0xC1B6
private const val FILE_PERMISSIONS: Int = 0x1A4
private const val DIRECTORY_PERMISSIONS: Int = 0x1ED
private const val USER: Int = 1_000
private const val GROUP: Int = 100
private const val SIZE: Long = 42
private const val MODIFIED: Long = 1_700_000_000
private const val MODIFIED_NANOS: Long = 5
private const val ACCESSED: Long = 1_700_000_001
private const val ACCESSED_NANOS: Long = 6
private const val CREATED: Long = 1_600_000_000
private const val CREATED_NANOS: Long = 7
private const val DEVICE: Long = 2_049
private const val INODE: Long = 123_456
private const val LINKS: Long = 2
private const val HAS_CREATION: Int = 1

private fun record(mode: Int, flags: Int = 0): ByteBuffer {
    val buffer = DirectBytes.allocated(PosixStatRecord.SIZE)
    listOf(mode, USER, GROUP, flags).forEachIndexed { index, value -> buffer.putInt(index * Int.SIZE_BYTES, value) }
    val longs = listOf(
        SIZE,
        MODIFIED,
        MODIFIED_NANOS,
        ACCESSED,
        ACCESSED_NANOS,
        CREATED,
        CREATED_NANOS,
        DEVICE,
        INODE,
        LINKS,
    )
    longs.forEachIndexed { index, value -> buffer.putLong((index + 2) * Long.SIZE_BYTES, value) }
    return buffer
}

class PosixStatRecordTest : FunSpec({
    context("decoding the stat record of the native library") {
        test("reads every field of a regular file") {
            val stat = PosixStatRecord.decode(record(REGULAR))

            stat.type shouldBe FileType.RegularFile
            stat.mode shouldBe FILE_PERMISSIONS
            stat.size shouldBe SIZE
            stat.lastModified shouldBe Instant.fromEpochSeconds(
                epochSeconds = MODIFIED,
                nanosecondAdjustment = MODIFIED_NANOS,
            )
            stat.lastAccess shouldBe Instant.fromEpochSeconds(
                epochSeconds = ACCESSED,
                nanosecondAdjustment = ACCESSED_NANOS,
            )
            stat.creation shouldBe null
            stat.device shouldBe DEVICE
            stat.inode shouldBe INODE
            stat.user shouldBe USER
            stat.group shouldBe GROUP
            stat.linkCount shouldBe LINKS
        }

        test("reads the creation time only where the system knows it") {
            PosixStatRecord.decode(record(REGULAR, flags = HAS_CREATION)).creation shouldBe
                Instant.fromEpochSeconds(epochSeconds = CREATED, nanosecondAdjustment = CREATED_NANOS)
        }

        test("tells the type of an entry") {
            PosixStatRecord.decode(record(DIRECTORY)).type shouldBe FileType.Directory
            PosixStatRecord.decode(record(LINK)).type shouldBe FileType.SymbolicLink
            PosixStatRecord.decode(record(SOCKET)).type shouldBe FileType.Other
            PosixStatRecord.decode(record(DIRECTORY)).mode shouldBe DIRECTORY_PERMISSIONS
        }
    }
})
