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
package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.failed
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DIRECTORY: Int = 3
private const val STAGED: String = ".staged"
private const val TARGET: String = "target"
private const val NEW: String = "new"
private const val OLD: String = "old"

private val refusedFlag: Raw<Unit> = FileError.InvalidPath.failed(INVALID)

private fun FakePosixEntries.renamed(isReplacing: Boolean = false): Raw<Unit> = PosixRenames(this).renamed(
    directory = DIRECTORY,
    name = STAGED,
    targetDirectory = DIRECTORY,
    targetName = TARGET,
    isReplacing = isReplacing,
)

class PosixRenamesTest : FunSpec({
    context("renaming where the system renames without replacing") {
        test("renames in one call and never links") {
            val entries = FakePosixEntries()
            entries.put(name = STAGED, content = NEW)

            entries.renamed().errorOrNull() shouldBe null

            entries.entries shouldBe mapOf(TARGET to NEW)
            entries.calls shouldBe listOf(RENAME)
        }

        test("keeps a failure that is no refusal of the flag") {
            val entries = FakePosixEntries(renamedExclusively = FileError.AlreadyExists.failed(EXISTING))
            entries.put(name = STAGED, content = NEW)
            entries.put(name = TARGET, content = OLD)

            entries.renamed().errorOrNull() shouldBe FileError.AlreadyExists

            entries.entries shouldBe mapOf(STAGED to NEW, TARGET to OLD)
            entries.calls shouldBe listOf(RENAME)
        }
    }

    context("renaming where the file system refuses to rename without replacing") {
        test("links the file to the target and removes the staged name") {
            val entries = FakePosixEntries(renamedExclusively = refusedFlag)
            entries.put(name = STAGED, content = NEW)

            entries.renamed().errorOrNull() shouldBe null

            entries.entries shouldBe mapOf(TARGET to NEW)
            entries.calls shouldBe listOf(RENAME, STAT, LINK, UNLINK)
        }

        test("links too when the system lacks the call") {
            val entries = FakePosixEntries(renamedExclusively = FileError.Unsupported.failed(NO_CALL))
            entries.put(name = STAGED, content = NEW)

            entries.renamed().errorOrNull() shouldBe null

            entries.entries shouldBe mapOf(TARGET to NEW)
        }

        test("never replaces an existing target and keeps the staged file") {
            val entries = FakePosixEntries(renamedExclusively = refusedFlag)
            entries.put(name = STAGED, content = NEW)
            entries.put(name = TARGET, content = OLD)

            entries.renamed().errorOrNull() shouldBe FileError.AlreadyExists

            entries.entries shouldBe mapOf(STAGED to NEW, TARGET to OLD)
            entries.calls shouldBe listOf(RENAME, STAT, LINK)
        }

        test("fails as unsupported where the file system refuses hard links") {
            val entries = FakePosixEntries(
                renamedExclusively = refusedFlag,
                linking = FileError.AccessDenied.failed(NOT_PERMITTED),
            )
            entries.put(name = STAGED, content = NEW)

            val renamed = entries.renamed() as Raw.Failed

            renamed.error shouldBe FileError.Unsupported
            renamed.code shouldBe NOT_PERMITTED
            entries.entries shouldBe mapOf(STAGED to NEW)
        }

        test("keeps a failure of the link that is no refusal") {
            val entries = FakePosixEntries(renamedExclusively = refusedFlag, linking = FileError.NoSpace.failed())
            entries.put(name = STAGED, content = NEW)

            entries.renamed().errorOrNull() shouldBe FileError.NoSpace
        }

        test("refuses a directory or a link as unsupported instead of renaming it") {
            listOf(FileType.Directory, FileType.SymbolicLink).forEach { type ->
                val entries = FakePosixEntries(renamedExclusively = refusedFlag)
                entries.put(name = STAGED, content = NEW, type = type)

                entries.renamed().errorOrNull() shouldBe FileError.Unsupported

                entries.entries shouldBe mapOf(STAGED to NEW)
                entries.calls shouldBe listOf(RENAME, STAT)
            }
        }

        test("reports a missing source") {
            val entries = FakePosixEntries(renamedExclusively = refusedFlag)

            entries.renamed().errorOrNull() shouldBe FileError.NotFound
        }

        test("reports a staged name that cannot be removed after the link") {
            val entries = FakePosixEntries(renamedExclusively = refusedFlag, unlinking = FileError.Busy.failed())
            entries.put(name = STAGED, content = NEW)

            entries.renamed().errorOrNull() shouldBe FileError.Busy

            entries.entries shouldBe mapOf(STAGED to NEW, TARGET to NEW)
        }
    }

    context("renaming with replacing") {
        test("never falls back to a link") {
            val entries = FakePosixEntries(renamedExclusively = refusedFlag)
            entries.put(name = STAGED, content = NEW)
            entries.put(name = TARGET, content = OLD)

            entries.renamed(isReplacing = true).errorOrNull() shouldBe null

            entries.entries shouldBe mapOf(TARGET to NEW)
            entries.calls shouldBe listOf(RENAME)
        }
    }
})
