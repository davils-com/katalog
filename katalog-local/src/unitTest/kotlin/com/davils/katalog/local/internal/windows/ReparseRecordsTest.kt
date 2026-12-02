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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.windows.fixture.WindowsBuffers
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TARGET: String = """C:\data\file"""
private const val PRINT_LENGTH: Int = 14
private const val ODD_LENGTH: Short = 3
private const val SUBSTITUTE_LENGTH: Int = 10
private const val UNKNOWN_TAG: Int = 0x8000_0017.toInt()

private fun buffer(): ByteBuffer = ByteBuffer.allocateDirect(ReparseRecords.MAX_SIZE).order(ByteOrder.LITTLE_ENDIAN)

class ReparseRecordsTest : FunSpec({
    context("a symbolic link") {
        test("is encoded and decoded again, absolute and relative") {
            val absolute = checkNotNull(ReparseRecords.encode(TARGET, isRelative = false))
            val relative = checkNotNull(ReparseRecords.encode("""..\x""", isRelative = true))

            ReparseRecords.decode(absolute, absolute.capacity()) shouldBe TARGET
            ReparseRecords.decode(relative, relative.capacity()) shouldBe """..\x"""
        }

        test("is refused when its target does not fit the largest record") {
            ReparseRecords.encode("a".repeat(LocalLimits.MAX_LINK_TARGET_LENGTH), isRelative = true) shouldBe null
            ReparseRecords.encode(
                "a".repeat(LocalLimits.MAX_LINK_TARGET_LENGTH / 2),
                isRelative = true,
            ) shouldNotBe null
        }
    }

    context("a record read from the disk") {
        test("gives the print name, else the substitute name of a link or a mount point") {
            val link = buffer()
            val linkLength = WindowsBuffers.reparse(
                target = link,
                tag = WindowsBuffers.SYMLINK,
                substitute = """\??\C:\x""",
                print = "",
                isRelative = false,
            )
            val mount = buffer()
            val mountLength = WindowsBuffers.reparse(
                target = mount,
                tag = WindowsBuffers.MOUNT_POINT,
                substitute = """\??\D:\""",
                print = """D:\""",
                isRelative = false,
            )

            ReparseRecords.decode(link, linkLength) shouldBe """\??\C:\x"""
            ReparseRecords.decode(mount, mountLength) shouldBe """D:\"""
        }

        test("is refused when it is short, unknown, empty or points outside the buffer") {
            val record = buffer()
            val length = WindowsBuffers.reparse(
                target = record,
                tag = WindowsBuffers.SYMLINK,
                substitute = "",
                print = "",
                isRelative = true,
            )

            ReparseRecords.decode(record, length) shouldBe null
            ReparseRecords.decode(record, 2) shouldBe null
            record.putInt(0, UNKNOWN_TAG)
            ReparseRecords.decode(record, ReparseRecords.MAX_SIZE) shouldBe null
            WindowsBuffers.reparse(
                target = record,
                tag = WindowsBuffers.SYMLINK,
                substitute = "ab",
                print = "cd",
                isRelative = true,
            )
            record.putShort(PRINT_LENGTH, ODD_LENGTH)
            record.putShort(SUBSTITUTE_LENGTH, (Short.MAX_VALUE - 1).toShort())
            ReparseRecords.decode(record, ReparseRecords.MAX_SIZE) shouldBe null
        }
    }
})
