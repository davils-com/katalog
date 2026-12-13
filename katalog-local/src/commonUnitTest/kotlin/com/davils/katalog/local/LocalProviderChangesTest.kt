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
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val OTHER: String = "other.md"

private val notes: RelativePath = RelativePath.parse(NOTES)
private val dir: RelativePath = RelativePath.parse("dir")
private val link: RelativePath = RelativePath.parse("link")
private val other: RelativePath = RelativePath.parse(OTHER)

class LocalProviderChangesTest : FunSpec({
    context("moving") {
        test("moves a file into a new directory and replaces only what it may") {
            written { written ->
                written.write(OTHER).valueOf()
                written.provider.createDirectory(dir).valueOf()
                written.provider.createSymbolicLink(link, OTHER).valueOf()

                val existing = written.provider.move(source = notes, target = other, isOverwriting = false)
                val onLink = written.provider.move(source = notes, target = link, isOverwriting = true)
                val fileOnDirectory = written.provider.move(source = notes, target = dir, isOverwriting = true)
                val directoryOnFile = written.provider.move(source = dir, target = other, isOverwriting = true)
                val moved = written.provider.move(
                    source = notes,
                    target = RelativePath.parse("new/place.md"),
                    isOverwriting = false,
                )
                val replaced = written.provider.move(
                    source = RelativePath.parse("new/place.md"),
                    target = other,
                    isOverwriting = true,
                )

                existing.failureOf() shouldBe FileFailure.AlreadyExists
                onLink.failureOf() shouldBe FileFailure.WrongKind(
                    expected = FileKind.File,
                    actual = FileKind.SymbolicLink,
                )
                fileOnDirectory.failureOf() shouldBe
                    FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                directoryOnFile.failureOf() shouldBe
                    FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
                moved.valueOf().size shouldBe HELLO.length.toLong()
                replaced.valueOf().size shouldBe HELLO.length.toLong()
                written.content(OTHER) shouldBe HELLO
            }
        }

        test("replaces an empty directory with a directory") {
            written { written ->
                written.write("full/x").valueOf()
                written.provider.createDirectory(dir).valueOf()

                val replaced = written.provider.move(
                    source = RelativePath.parse("full"),
                    target = dir,
                    isOverwriting = true,
                )

                replaced.valueOf().kind shouldBe FileKind.Directory
                written.content("dir/x") shouldBe "new"
            }
        }

        test("reports a missing source") {
            written(configure = { durability = Durability.Fast }) { written ->
                val missing = written.provider.move(source = other, target = dir, isOverwriting = false)

                missing.failureOf() shouldBe FileFailure.NotFound
            }
        }
    }

    context("creating a link") {
        test("refuses a target that is empty, too long or holds a null character") {
            written { written ->
                val long = "a".repeat(LocalLimits.MAX_LINK_TARGET_LENGTH + 1)
                val unsupported = FileFailure.Unsupported(FileOperation.Create)

                written.provider.createSymbolicLink(link, "").failureOf() shouldBe unsupported
                written.provider.createSymbolicLink(link, long).failureOf() shouldBe unsupported
                written.provider.createSymbolicLink(link, "a\u0000b").failureOf() shouldBe unsupported
                written.provider.createSymbolicLink(RelativePath.parse("deep/link"), NOTES).valueOf()
                written.provider
                    .createSymbolicLink(link, NOTES)
                    .valueOf()
                    .kind shouldBe FileKind.SymbolicLink
                written.provider.createSymbolicLink(link, NOTES).failureOf() shouldBe FileFailure.AlreadyExists
            }
        }

        test("is read back, and reading a file as a link names its kind") {
            written { written ->
                written.provider.createSymbolicLink(link, NOTES).valueOf()

                written.provider.readLink(link).valueOf() shouldBe NOTES
                written.provider
                    .attributes(link)
                    .valueOf()
                    .linkTarget shouldBe NOTES
                written.provider.readLink(notes).failureOf() shouldBe
                    FileFailure.WrongKind(expected = FileKind.SymbolicLink, actual = FileKind.File)
            }
        }
    }

    context("deleting") {
        test("removes a file and refuses a directory that is not empty") {
            written { written ->
                written.write("dir/x").valueOf()

                written.provider.delete(dir).failureOf() shouldBe FileFailure.NotEmpty
                written.provider.delete(notes).valueOf()
                written.names() shouldBe listOf("dir")
            }
        }
    }
})
