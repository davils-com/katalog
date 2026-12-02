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

package com.davils.katalog.local

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.WrittenProvider
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.MemoryNode
import com.davils.katalog.local.internal.provider.ProviderFailures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString

private const val PARENTED: String = "dir/x"
private const val RACED: String = "raced"
private const val FRESH: String = "fresh"
private const val THEIRS: String = "theirs"

private val io: FileFailure = FileFailure.Unavailable(ProviderFailures.INPUT_OUTPUT)

class LocalProviderWritesTest : FunSpec({
    context("creating the parents of a file") {
        test("refuses a parent that is a file and one the disk cannot inspect or create") {
            val written = WrittenProvider()

            val parentIsFile = written.write("$NOTES/x").failureOf()
            parentIsFile shouldBe FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
            written.disk.fail(call = DiskCall.Attributes, failure = HostFailure.Io, name = "dir", times = 2)
            written.write(PARENTED).failureOf() shouldBe io
            written.disk.fail(DiskCall.CreateDirectory, HostFailure.Io, name = "dir")
            written.write(PARENTED).failureOf() shouldBe io
        }

        test("accepts a parent that another writer created at the same time") {
            val written = WrittenProvider()
            written.disk.before(DiskCall.CreateDirectory) { name ->
                if (name == "dir") written.disk.directory(written.root, name)
            }
            written.disk.fail(DiskCall.CreateDirectory, HostFailure.AlreadyExists, name = "dir")

            written.write(PARENTED).valueOf()
            (written.root.children.getValue("dir") as MemoryNode.Directory).children.keys shouldBe setOf("x")
        }
    }

    context("writing") {
        test("refuses a directory, a target it cannot inspect and a staged file it cannot open") {
            val written = WrittenProvider()
            written.disk.directory(written.root, "dir")

            val directory = written.write("dir").failureOf()
            directory shouldBe FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
            written.disk.fail(DiskCall.Attributes, HostFailure.Io, name = NOTES)
            written.write(NOTES).failureOf() shouldBe io
            written.disk.fail(DiskCall.OpenFile, HostFailure.Io)
            written.write(NOTES).failureOf() shouldBe io
        }

        test("refuses to append to a file that is already beyond the limit") {
            val written = WrittenProvider()

            val refused = written.write(NOTES, mode = WriteMode.Append, maxSize = 2).failureOf()

            refused shouldBe FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = 5, allowed = 2)
        }

        test("keeps the old content when the copy for an append fails") {
            val written = WrittenProvider()

            written.disk.fail(DiskCall.OpenFile, HostFailure.Io, name = NOTES)
            written.write(NOTES, mode = WriteMode.Append).failureOf() shouldBe io
            written.disk.fail(DiskCall.Read, HostFailure.Io)
            written.write(NOTES, mode = WriteMode.Append).failureOf() shouldBe io
            written.disk.fail(DiskCall.Write, HostFailure.Io)
            written.write(NOTES, mode = WriteMode.Append).failureOf() shouldBe io
            written.disk.fail(DiskCall.Write, HostFailure.Io)
            written.write(NOTES).failureOf() shouldBe io
            written.content(NOTES) shouldBe "hello"
            written.write(NOTES, mode = WriteMode.Append).valueOf()
            written.content(NOTES) shouldBe "hellonew"
        }

        test("refuses to create a file that another writer claimed meanwhile and leaves it alone") {
            val written = WrittenProvider()
            written.disk.before(DiskCall.OpenFile) { name ->
                if (name == RACED && RACED !in written.root.children) {
                    written.disk.file(
                        parent = written.root,
                        name = RACED,
                        content = THEIRS,
                    )
                }
            }

            written.write(RACED, mode = WriteMode.CreateNew).failureOf() shouldBe FileFailure.AlreadyExists
            written.content(RACED) shouldBe THEIRS
            written.root.children.keys shouldBe setOf(NOTES, RACED)
        }

        test("creates a new file through a claim and removes its own claim when the write fails") {
            val written = WrittenProvider()

            written.write(FRESH, mode = WriteMode.CreateNew).valueOf()
            written.content(FRESH) shouldBe "new"
            written.disk.fail(DiskCall.Write, HostFailure.Io)
            written.write(RACED, mode = WriteMode.CreateNew).failureOf() shouldBe io
            written.root.children.keys shouldBe setOf(NOTES, FRESH)
        }

        test("keeps a file that replaced its claim when the write fails") {
            val written = WrittenProvider()
            written.disk.before(
                DiskCall.Write,
            ) { written.disk.file(parent = written.root, name = RACED, content = THEIRS) }
            written.disk.fail(DiskCall.Write, HostFailure.Io)

            written.write(RACED, mode = WriteMode.CreateNew).failureOf() shouldBe io
            written.content(RACED) shouldBe THEIRS
        }

        test("reports a full disk as the limit of the storage space") {
            val written = WrittenProvider()
            written.disk.fail(DiskCall.Write, HostFailure.NoSpace)

            val full = written.write(NOTES).failureOf()

            full shouldBe FileFailure.LimitExceeded(limit = FileLimit.StorageSpace, actual = 3, allowed = 0)
            written.content(NOTES) shouldBe "hello"
        }
    }

    context("reading") {
        test("emits nothing for an empty range and the failure of the disk") {
            val written = WrittenProvider()
            val notes = RelativePath.parse(NOTES)

            val empty = written.provider.read(path = notes, offset = 0, length = 0, chunkSize = 4)
            empty.toList().shouldBeEmpty()
            written.disk.fail(DiskCall.Read, HostFailure.Io)
            val failed = written.provider.read(path = notes, offset = 0, length = null, chunkSize = 4).toList()
            failed.map { result -> result.failureOf() } shouldBe listOf(io)
            val bytes = written.provider.read(path = notes, offset = 0, length = null, chunkSize = 4).toList()
            bytes.map { result -> result.valueOf() } shouldBe listOf(
                ByteString("hell".encodeToByteArray()),
                ByteString("o".encodeToByteArray()),
            )
        }
    }
})
