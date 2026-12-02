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

package com.davils.katalog.core

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.file.getOrNull
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.LineArchiveOpener
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.ScriptedProvider
import com.davils.katalog.core.fixture.archiveOf
import com.davils.katalog.core.fixture.incomplete
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.onlyEvent
import com.davils.katalog.core.fixture.other
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.path.Path
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.toList

private const val TEXT: String = "hello"
private val LOCKED: FileFailure = FileFailure.Locked
private val DOWN: FileFailure = FileFailure.Unavailable("down")

private fun FileSystemBuilder.scripted(scripted: ScriptedProvider, plain: Boolean = true) {
    mount(MEMORY) {
        provider = scripted
        isWatched = false
    }
    if (plain) mount(OTHER) { memory() }
}

private fun FileSystemBuilder.scriptedTarget(scripted: ScriptedProvider) {
    mount(MEMORY) { memory() }
    mount(OTHER) {
        provider = scripted
        isWatched = false
    }
}

private const val ATTRIBUTES: String = "attributes"
private const val DEVICE: String = "device"
private const val TREE_A_MD: String = "tree/a.md"
private const val TREE_B_MD: String = "tree/b.md"

class FailurePathsTest : FunSpec({
    coroutineTestScope = true

    context("moves") {
        test("refuse a target the gate refuses") {
            usingFiles { files ->
                files.writeText(memory("a.md"), TEXT)
                files.move(source = memory("a.md"), target = memory(".katalog-x")).problem shouldBe
                    FileFailure.AccessDenied(FileOperation.Create, AccessRefusal.ReservedName)
            }
        }

        test("report a source they copied but could not delete") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = TREE_A_MD, text = TEXT)
            scripted.fail(operation = "delete", path = TREE_A_MD, failure = LOCKED)
            usingFiles(block = { scripted(scripted) }) { files ->
                val failure = files.move(source = memory("tree"), target = other("tree")).incomplete
                failure.rollback shouldBe Rollback.NotPossible
                files.readText(other(TREE_A_MD)).getOrThrow() shouldBe TEXT
            }
        }

        test("roll back when the source changed while it was copied") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "a.md", text = TEXT)
            scripted.grow("a.md", after = 2)
            usingFiles(block = { scripted(scripted) }) { files ->
                val failure = files.move(source = memory("a.md"), target = other("a.md")).incomplete
                val only = failure.failures.single()
                only.failure.shouldBeInstanceOf<FileFailure.Unavailable>()
                failure.rollback shouldBe Rollback.Completed
                files.exists(other("a.md")).getOrThrow() shouldBe false
            }
        }

        test("roll back when the copy does not match its source") {
            val scripted = ScriptedProvider()
            scripted.fail(operation = "shrink", path = "a.md", failure = LOCKED)
            usingFiles(block = { scriptedTarget(scripted) }) { files ->
                files.writeText(memory("a.md"), TEXT)
                val failure = files.move(source = memory("a.md"), target = other("a.md")).incomplete
                val only = failure.failures.single()
                only.failure.shouldBeInstanceOf<FileFailure.Corrupt>()
            }
        }
    }

    context("copies") {
        test("refuse an entry that is no file, directory or link") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = DEVICE, text = TEXT)
            scripted.pretend(DEVICE, FileKind.Other)
            usingFiles(block = { scripted(scripted) }) { files ->
                val failure = files.copy(source = memory(DEVICE), target = other(DEVICE)).incomplete
                failure.failures.single().failure shouldBe FileFailure.Unsupported(FileOperation.Read)
            }
        }

        test("report a directory they could not list and a file they could not read") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "tree/sub/a.md", text = TEXT)
            scripted.memory.put(path = TREE_B_MD, text = TEXT)
            scripted.fail(operation = "list", path = "tree/sub", failure = DOWN)
            scripted.fail(operation = "read", path = TREE_B_MD, failure = FileFailure.Corrupt("bad"))
            usingFiles(block = { scripted(scripted) }) { files ->
                val failure = files.copy(source = memory("tree"), target = other("tree")).incomplete
                failure.failures.map { found -> found.failure } shouldContain DOWN
                failure.failures.map { found -> found.failure } shouldContain FileFailure.Corrupt("bad")
            }
        }

        test("report a rollback that failed") {
            val scripted = ScriptedProvider()
            scripted.fail(operation = "write", path = TREE_B_MD, failure = LOCKED)
            scripted.fail(operation = "delete", path = TREE_A_MD, failure = LOCKED)
            usingFiles(block = { scriptedTarget(scripted) }) { files ->
                files.writeText(memory(TREE_A_MD), TEXT)
                files.writeText(memory(TREE_B_MD), TEXT)
                files.copy(source = memory("tree"), target = other("tree")).incomplete.rollback shouldBe Rollback.Failed
            }
        }
    }

    context("deletions") {
        test("report a directory they could not list") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "tree/sub/a.md", text = TEXT)
            scripted.fail(operation = "list", path = "tree/sub", failure = DOWN)
            usingFiles(block = { scripted(scripted) }) { files ->
                val failures = files.delete(memory("tree"), isRecursive = true).incomplete.failures
                failures.single().failure shouldBe DOWN
            }
        }
    }

    context("refreshes and walks") {
        test("resynchronise what they cannot list and drop what is gone") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "dir/a.md", text = TEXT)
            scripted.memory.put(path = "gone/b.md", text = TEXT)
            usingFiles(block = { scripted(scripted, plain = false) }) { files ->
                files.refresh(Path.root(MEMORY), isRecursive = true).getOrThrow()
                scripted.fail(operation = "list", path = "dir", failure = DOWN)
                scripted.fail(operation = "list", path = "gone", failure = FileFailure.NotFound)
                val batch = files.refresh(Path.root(MEMORY), isRecursive = true).getOrThrow()
                val resynchronized = batch.events.filterIsInstance<FileEvent.Resynchronized>()
                resynchronized.single().path shouldBe memory("dir")
                batch.events.filterIsInstance<FileEvent.Deleted>().map { event -> event.path } shouldContain memory(
                    "gone",
                )
                scripted.fail(operation = ATTRIBUTES, path = "dir", failure = DOWN)
                files.refresh(memory("dir")).onlyEvent.shouldBeInstanceOf<FileEvent.Resynchronized>()
                scripted.fail(operation = ATTRIBUTES, path = "gone", failure = FileFailure.NotFound)
                files.refresh(memory("gone")).getOrThrow().events shouldBe emptyList()
            }
        }

        test("emit a failure for a directory they cannot list and go on") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "tree/bad/a.md", text = TEXT)
            scripted.memory.put(path = "tree/good/b.md", text = TEXT)
            scripted.fail(operation = "list", path = "tree/bad", failure = DOWN)
            usingFiles(block = { scripted(scripted, plain = false) }) { files ->
                val results = files.walk(memory("tree")).toList()
                results.mapNotNull { result -> result.problem } shouldBe listOf(DOWN)
                results.mapNotNull { result -> result.getOrNull()?.name } shouldContain "b.md"
                files.list(memory("tree/bad")).problem shouldBe DOWN
            }
        }
    }

    context("archives and permissions") {
        test("pass the failure of the host of an archive") {
            val scripted = ScriptedProvider()
            usingFiles(block = {
                scripted(scripted, plain = false)
                opener(LineArchiveOpener())
            }) { files ->
                files.write(memory("a.arc"), archiveOf("x" to TEXT))
                scripted.fail(operation = ATTRIBUTES, path = "a.arc", failure = DOWN)
                files.stat(Path.parse("memory://a.arc!/x")).problem shouldBe DOWN
            }
        }

        test("record no permissions they could not set") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "a.md", text = TEXT)
            scripted.fail(operation = "setPermissions", path = "a.md", failure = LOCKED)
            usingFiles(block = { scripted(scripted, plain = false) }) { files ->
                files.setPermissions(memory("a.md"), FilePermissions.NONE).problem shouldBe LOCKED
            }
        }
    }
})
