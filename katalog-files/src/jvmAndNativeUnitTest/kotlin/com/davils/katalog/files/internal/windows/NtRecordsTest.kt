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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.windows.fixture.NtBytes
import com.davils.katalog.files.internal.windows.fixture.NtFixture
import com.davils.katalog.files.internal.windows.fixture.NtNode
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll

private const val MAX_RANDOM: Int = 512
private const val PAGE: Int = 256
private const val ENTRY_NAME_LENGTH: Int = 60
private const val ODD: Int = 3
private const val MISALIGNED: Int = 70
private const val NODE_ID: Long = 0x1234
private const val VOLUME: Long = 0xABCD
private const val SIZE: Long = 42
private const val FILE: String = "a.txt"
private const val NEGATIVE: Int = -2
private val DOTS: List<String> = listOf(".", "..", "a.txt")
private const val IDENTITY: String = "abcd:ffffffffffffffff0000000000001234"

class NtRecordsTest : FunSpec({
    context("reading the stat record") {
        test("reads every field at its offset") {
            val node = NtNode.File(NODE_ID)
            node.content = ByteArray(SIZE.toInt())
            node.links = 2
            node.attributes = NtConstants.ATTRIBUTE_READONLY
            val bytes = ByteArray(NtConstants.STAT_SIZE)
            NtBytes.stat(bytes, node)

            val stat = NtRecords.stat(bytes)

            stat.size shouldBe SIZE
            stat.linkCount shouldBe 2
            stat.attributes shouldBe NtConstants.ATTRIBUTE_READONLY
            stat.lastWrite shouldBe node.lastWrite
            stat.creation shouldBe node.creation
            stat.lastAccess shouldBe node.lastAccess
            stat.reparseTag shouldBe 0
        }

        test("reads a short record as zeros") {
            val stat = NtRecords.stat(ByteArray(NtConstants.STAT_SIZE / 2))

            stat.size shouldBe 0L
            stat.attributes shouldBe 0
        }
    }

    context("reading the identity") {
        test("writes the volume and the whole file id in hexadecimal") {
            val bytes = ByteArray(NtConstants.IDENTITY_SIZE)
            NtBytes.identity(target = bytes, volume = VOLUME, id = NODE_ID)
            NtBytes.putLong(bytes, Long.SIZE_BYTES * 2, -1)

            NtRecords.identity(bytes) shouldBe IDENTITY
        }
    }

    context("reading directory pages") {
        test("reads every entry of a page") {
            val page = ByteArray(PAGE)
            val length = NtBytes.entries(page, DOTS)

            NtRecords.names(page, length.toLong()) shouldBe DOTS
            NtRecords.names(page, PAGE.toLong()) shouldBe DOTS
        }

        test("refuses a page whose entries leave it, overlap or have an odd name") {
            val page = ByteArray(PAGE)
            NtBytes.entries(page, listOf("a", "b"))
            val short = page.copyOf()
            val odd = page.copyOf()
            NtBytes.putInt(target = odd, offset = ENTRY_NAME_LENGTH, value = ODD)
            val misaligned = page.copyOf()
            NtBytes.putInt(target = misaligned, offset = 0, value = MISALIGNED)
            val outside = page.copyOf()
            NtBytes.putInt(target = outside, offset = 0, value = PAGE)
            val negative = page.copyOf()
            NtBytes.putInt(target = negative, offset = ENTRY_NAME_LENGTH, value = NEGATIVE)
            val tooSmall = page.copyOf()
            NtBytes.putInt(target = tooSmall, offset = 0, value = Long.SIZE_BYTES)

            NtRecords.names(short, length = NtBytes.sizeOf("a").toLong()) shouldBe null
            listOf(odd, misaligned, outside, negative, tooSmall).forEach { hostile ->
                NtRecords.names(hostile, PAGE.toLong()) shouldBe null
            }
            NtRecords.names(page, length = -1) shouldBe null
        }

        test("never throws, whatever the bytes and the length") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_RANDOM), Arb.byte()), Arb.long()) { bytes, length ->
                NtRecords.names(bytes, length)
                NtRecords.stat(bytes)
                NtRecords.identity(bytes)
                NtRecords.text(bytes, length)
            }
        }

        test("never throws for a page full of entries with random fields") {
            checkAll(Arb.int(), Arb.int()) { next, nameLength ->
                val page = ByteArray(PAGE)
                NtBytes.putInt(target = page, offset = 0, value = next)
                NtBytes.putInt(target = page, offset = ENTRY_NAME_LENGTH, value = nameLength)

                NtRecords.names(page, PAGE.toLong())
            }
        }
    }

    context("reading texts") {
        test("reads only a text that fits its buffer") {
            val bytes = ByteArray(PAGE)
            NtBytes.text(bytes, 0, "abc")

            NtRecords.text(bytes, characters = ODD.toLong()) shouldBe "abc"
            NtRecords.int32(bytes, offset = -1) shouldBe 0
            NtRecords.text(bytes, characters = 0) shouldBe null
            NtRecords.text(bytes, characters = PAGE / 2L) shouldBe null
        }
    }

    context("hostile records of the system") {
        test("a hostile listing fails or ends, never loops") {
            val fixture = NtFixture()
            val page = ByteArray(PAGE)
            NtBytes.entries(page, listOf("x"))
            fixture.api.hostilePage = page
            val root = fixture.root()

            root.names(limit = ODD) shouldFailWith FileError.LimitExceeded
            NtBytes.entries(page, listOf(".", ".", "."))
            root.names(limit = ODD) shouldFailWith FileError.LimitExceeded
            fixture.api.hostilePage = ByteArray(
                PAGE,
            ).also { bytes -> NtBytes.putInt(target = bytes, offset = 0, value = ODD) }
            root.names(limit = ODD) shouldFailWith FileError.Failed
        }

        test("a last page without the dot entries still counts against the limit") {
            val fixture = NtFixture()
            val page = ByteArray(PAGE)
            NtBytes.entries(page, listOf("x", "y", "z"))
            val root = fixture.root()
            fixture.api.hostilePage = page
            fixture.api.fail("readDirectory", NtErrors.ERROR_NO_MORE_FILES, after = 1)

            root.names(limit = 2) shouldFailWith FileError.LimitExceeded
        }

        test("hostile stat and identity records never throw") {
            checkAll(Arb.byteArray(Arb.int(0..NtConstants.STAT_SIZE), Arb.byte())) { bytes ->
                val fixture = NtFixture()
                fixture.api.file(fixture.data, FILE)
                val root = fixture.root()
                fixture.api.hostileStat = bytes
                fixture.api.hostileIdentity = bytes

                val found = root.attributes(FILE, isFollowingLinks = true)

                (found is Raw.Ok || found is Raw.Failed) shouldBe true
            }
        }

        test("hostile reparse records never throw") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_RANDOM), Arb.byte())) { bytes ->
                val fixture = NtFixture()
                fixture.api.link(parent = fixture.data, name = "link", target = "a")
                fixture.api.hostileReparse = bytes

                val read = fixture.handle.readSymbolicLink("link")

                (read is Raw.Ok || read is Raw.Failed) shouldBe true
            }
        }

        test("hostile pages never throw") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_RANDOM), Arb.byte())) { bytes ->
                val fixture = NtFixture()
                fixture.api.hostilePage = bytes

                val listed = fixture.handle.names(limit = ODD)

                (listed is Raw.Ok || listed is Raw.Failed) shouldBe true
            }
        }
    }

    context("decoding names of pages written by the fixture") {
        test("keeps the order of the entries") {
            val page = ByteArray(PAGE)
            NtBytes.entries(page, listOf("b", "a"))

            checkNotNull(NtRecords.names(page, PAGE.toLong())) shouldContainExactly listOf("b", "a")
        }
    }
})
