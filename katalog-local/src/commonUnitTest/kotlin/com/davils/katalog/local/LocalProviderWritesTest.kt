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
import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.files.info
import com.davils.katalog.files.permissions
import com.davils.katalog.files.setPermissions
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import com.davils.katalog.local.internal.disk.ProviderFailures
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val PARENTED: String = "dir/x"
private const val FRESH: String = "fresh"
private const val OWNER_READ_WRITE: Int = 0x180
private const val OWNER_READ_EXECUTE: Int = 0x140
private const val SHARED_FILE: Int = 0x1A4
private const val OWNER_ONLY_DIRECTORY: Int = 0x1C0

private val notes: RelativePath = RelativePath.parse(NOTES)
private val readOnly: FilePermissions = FilePermissions.of(
    listOf(FilePermission.OwnerRead, FilePermission.OwnerWrite, FilePermission.ReadOnly),
)

class LocalProviderWritesTest : FunSpec({
    context("creating the parents of a file") {
        test("creates every missing parent and refuses a parent that is a file") {
            written { written ->
                written.write(PARENTED).valueOf()
                written.content(PARENTED) shouldBe "new"

                val parentIsFile = written.write("$NOTES/x").failureOf()

                parentIsFile shouldBe FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
            }
        }

        test("creates parents for their owner only where asked") {
            written(configure = { isOwnerOnly = true }) { written ->
                written.write(PARENTED).valueOf()

                val mode = written.root
                    .directory("dir")
                    .info()
                    .permissions
                    ?.mode
                if (isPosix) mode shouldBe OWNER_ONLY_DIRECTORY
                if (isPosix) {
                    written.root
                        .file(PARENTED)
                        .info()
                        .permissions
                        ?.mode shouldBe OWNER_READ_WRITE
                }
            }
        }

        test("reports a parent the operating system denies as unavailable").config(enabledIf = { isPosix }) {
            written { written ->
                val locked = written.root.directory("locked")
                written.provider.createDirectory(RelativePath.parse("locked")).valueOf()
                locked.setPermissions(permissions(OWNER_READ_EXECUTE))

                val denied = written.write("locked/x").failureOf()
                val nested = written.write("locked/deeper/x").failureOf()

                locked.setPermissions(permissions(OWNER_ONLY_DIRECTORY))
                denied shouldBe FileFailure.Unavailable(ProviderFailures.DENIED)
                nested shouldBe FileFailure.Unavailable(ProviderFailures.DENIED)
            }
        }
    }

    context("writing") {
        test("replaces a file atomically, keeps its permissions and leaves no staging file") {
            written { written ->
                if (isPosix) written.root.file(NOTES).setPermissions(permissions(OWNER_READ_WRITE))

                val attributes = written.write(NOTES).valueOf()

                attributes shouldBe written.provider.attributes(RelativePath.parse(NOTES)).valueOf()
                written.content(NOTES) shouldBe "new"
                written.names() shouldBe listOf(NOTES)
                if (isPosix) {
                    written.root
                        .file(NOTES)
                        .info()
                        .permissions
                        ?.mode shouldBe OWNER_READ_WRITE
                }
            }
        }

        test("creates a file readable by others unless the provider is for its owner only") {
            written { written ->
                written.write(FRESH).valueOf()

                if (isPosix) {
                    written.root
                        .file(FRESH)
                        .info()
                        .permissions
                        ?.mode shouldBe SHARED_FILE
                }
            }
        }

        test("writes without flushing the directory when the mount is fast") {
            written(configure = { durability = Durability.Fast }) { written ->
                written.write(PARENTED).valueOf()
                written.provider.delete(RelativePath.parse(PARENTED)).valueOf()

                written.names() shouldBe listOf(NOTES, "dir")
            }
        }

        test("refuses a directory, the root and an existing file for a new one") {
            written { written ->
                written.provider.createDirectory(RelativePath.parse("dir")).valueOf()

                val directory = written.write("dir").failureOf()
                val existing = written.write(NOTES, mode = WriteMode.CreateNew).failureOf()

                directory shouldBe FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                existing shouldBe FileFailure.AlreadyExists
                written.write(FRESH, mode = WriteMode.CreateNew).valueOf()
                written.content(FRESH) shouldBe "new"
                written.content(NOTES) shouldBe HELLO
            }
        }

        test("appends to the old content and refuses a file that is already beyond the limit") {
            written { written ->
                val refused = written.write(NOTES, mode = WriteMode.Append, maxSize = 2).failureOf()

                refused shouldBe FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = 5, allowed = 2)
                written.write(NOTES, mode = WriteMode.Append).valueOf()
                written.content(NOTES) shouldBe "hellonew"
                written.write(FRESH, mode = WriteMode.Append).valueOf()
                written.content(FRESH) shouldBe "new"
            }
        }

        test("refuses content beyond the limit and keeps the old content") {
            written { written ->
                val refused = written.write(NOTES, maxSize = 2).failureOf()

                refused shouldBe FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = 3, allowed = 2)
                written.content(NOTES) shouldBe HELLO
                written.names() shouldBe listOf(NOTES)
            }
        }

        test("removes its staging file when the content fails or is cancelled") {
            written { written ->
                val broken = flow {
                    emit("partial".encodeToByteString())
                    error("broken")
                }
                val cancelled = flow {
                    emit("partial".encodeToByteString())
                    throw CancellationException("cancelled")
                }

                shouldThrow<IllegalStateException> {
                    written.provider.write(path = notes, chunks = broken, mode = WriteMode.Replace, maxSize = 64)
                }
                shouldThrow<CancellationException> {
                    written.provider.write(path = notes, chunks = cancelled, mode = WriteMode.Replace, maxSize = 64)
                }

                written.content(NOTES) shouldBe HELLO
                written.names() shouldBe listOf(NOTES)
            }
        }
    }

    context("reading") {
        test("emits nothing for an empty range and the content in chunks") {
            written { written ->
                val empty = written.provider.read(path = notes, offset = 0, length = 0, chunkSize = 4)
                val beyond = written.provider.read(path = notes, offset = 9, length = null, chunkSize = 4)
                val bytes = written.provider.read(path = notes, offset = 0, length = null, chunkSize = 4).toList()
                val huge = written.provider.read(path = notes, offset = 1, length = Long.MAX_VALUE, chunkSize = 8)

                empty.toList().shouldBeEmpty()
                beyond.toList().shouldBeEmpty()
                bytes.map { result -> result.valueOf() } shouldBe listOf(
                    ByteString("hell".encodeToByteArray()),
                    ByteString("o".encodeToByteArray()),
                )
                huge.toList().map { result -> result.valueOf() } shouldBe listOf(ByteString("ello".encodeToByteArray()))
            }
        }

        test("emits the failure of a directory and of a missing file") {
            written { written ->
                written.provider.createDirectory(RelativePath.parse("dir")).valueOf()

                val directory = written.provider.read(
                    path = RelativePath.parse("dir"),
                    offset = 0,
                    length = null,
                    chunkSize = 4,
                )
                val missing = written.provider.read(
                    path = RelativePath.parse("x"),
                    offset = 0,
                    length = null,
                    chunkSize = 4,
                )

                directory.toList().map { result -> result.failureOf() } shouldBe listOf(
                    FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory),
                )
                missing.toList().map { result -> result.failureOf() } shouldBe listOf(FileFailure.NotFound)
            }
        }
    }

    context("permissions") {
        test("are set on a file, through a link it follows, and refused on the root") {
            written { written ->
                written.provider.createSymbolicLink(RelativePath.parse("link"), NOTES).valueOf()

                written.provider.setPermissions(RelativePath.parse("link"), readOnly).valueOf()
                val granted = written.provider.permissions(notes).valueOf()
                val root = written.provider.setPermissions(RelativePath.EMPTY, readOnly).failureOf()
                written.provider.setPermissions(notes, FilePermissions.OWNER_ONLY).valueOf()

                (FilePermission.OwnerWrite in granted) shouldBe false
                root shouldBe FileFailure.ConfinementBreach
            }
        }

        test("are refused on a link the provider does not follow") {
            written(configure = { symbolicLinks = SymbolicLinkPolicy.DoNotFollow }) { written ->
                written.provider.createSymbolicLink(RelativePath.parse("link"), NOTES).valueOf()

                val link = written.provider.setPermissions(RelativePath.parse("link"), readOnly).failureOf()

                link shouldBe FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.SymbolicLink)
                (FilePermission.OwnerWrite in written.provider.permissions(notes).valueOf()) shouldBe true
            }
        }
    }
})
