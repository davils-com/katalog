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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DEDUPLICATION_TAG: Int = 0x80000013L.toInt()
private const val TICKS: Long = 134_116_416_000_000_000
private const val SIZE: Long = 7

private fun statOf(attributes: Int, tag: Int = 0, linkCount: Int = 1): NtStat = NtStat(
    creation = TICKS,
    lastAccess = TICKS + 1,
    lastWrite = TICKS + 2,
    size = SIZE,
    attributes = attributes,
    reparseTag = tag,
    linkCount = linkCount,
)

class NtStatTest : FunSpec({
    context("typing entries") {
        test("takes the symbolic link tag for a link, also on a directory") {
            val reparse = NtConstants.ATTRIBUTE_REPARSE_POINT

            statOf(attributes = reparse, tag = NtConstants.TAG_SYMLINK).type shouldBe FileType.SymbolicLink
            statOf(attributes = reparse or NtConstants.ATTRIBUTE_DIRECTORY, tag = NtConstants.TAG_SYMLINK).type shouldBe
                FileType.SymbolicLink
        }

        test("takes a junction and a device for another kind of entry") {
            val junction = statOf(
                attributes = NtConstants.ATTRIBUTE_REPARSE_POINT or NtConstants.ATTRIBUTE_DIRECTORY,
                tag = NtConstants.TAG_MOUNT_POINT,
            )

            junction.type shouldBe FileType.Other
            junction.isLink shouldBe true
            statOf(NtConstants.ATTRIBUTE_DEVICE).type shouldBe FileType.Other
        }

        test("takes a reparse point that names no other entry for what it holds") {
            val reparse = NtConstants.ATTRIBUTE_REPARSE_POINT

            statOf(
                attributes = reparse or NtConstants.ATTRIBUTE_DIRECTORY,
                tag = DEDUPLICATION_TAG,
            ).type shouldBe FileType.Directory
            statOf(attributes = reparse, tag = DEDUPLICATION_TAG).type shouldBe FileType.RegularFile
            statOf(attributes = reparse, tag = DEDUPLICATION_TAG).isLink shouldBe false
            statOf(attributes = 0, tag = NtConstants.TAG_SYMLINK).type shouldBe FileType.RegularFile
        }
    }

    context("describing entries") {
        test("hands on the size, the times, the bits of DOS and the links") {
            val bits = NtConstants.ATTRIBUTE_READONLY or NtConstants.ATTRIBUTE_SYSTEM
            val attributes = statOf(bits, linkCount = -1).attributesWith(key = "k")

            attributes.size shouldBe SIZE
            attributes.creation shouldBe NtTicks.instantOf(TICKS)
            attributes.lastAccess shouldBe NtTicks.instantOf(TICKS + 1)
            attributes.lastModified shouldBe NtTicks.instantOf(TICKS + 2)
            attributes.dosAttributes shouldBe setOf(DosAttribute.ReadOnly, DosAttribute.System)
            attributes.linkCount shouldBe UInt.MAX_VALUE.toLong()
            attributes.key shouldBe FileKey("k")
            attributes.group shouldBe null
            statOf(0).attributesWith(key = null).key shouldBe null
        }
    }

    context("changing bits of DOS") {
        test("keeps the settable bits and drops the others") {
            val stat = statOf(NtConstants.ATTRIBUTE_DIRECTORY or NtConstants.ATTRIBUTE_ARCHIVE)

            stat.attributesChanged(DosAttribute.Hidden, isEnabled = true) shouldBe
                (NtConstants.ATTRIBUTE_ARCHIVE or NtConstants.ATTRIBUTE_HIDDEN)
            stat.attributesChanged(DosAttribute.Archive, isEnabled = false) shouldBe NtConstants.ATTRIBUTE_NORMAL
        }
    }
})
