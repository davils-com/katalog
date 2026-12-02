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

import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.CancellingProvider
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.HangingProvider
import com.davils.katalog.core.fixture.LineArchiveOpener
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.ScriptedProvider
import com.davils.katalog.core.fixture.archiveOf
import com.davils.katalog.core.fixture.gaugeOf
import com.davils.katalog.core.fixture.incomplete
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.namesIn
import com.davils.katalog.core.fixture.onlyEvent
import com.davils.katalog.core.fixture.onlyProblem
import com.davils.katalog.core.fixture.other
import com.davils.katalog.core.fixture.parentOf
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.problems
import com.davils.katalog.core.fixture.sumOf
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.fixture.values
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.kollect.core.health.Health
import com.davils.kollect.core.health.ReasonCode
import com.davils.kollect.core.meterRegistry
import com.davils.konfetti.testing.testEventBus
import com.davils.kore.core.principal.principal
import com.davils.kore.core.principal.withPrincipal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.time.Instant

private const val TEXT: String = "hello"
private const val FAULTS: Int = 20
private const val EVENTS: Int = 8
private val DOWN: FileFailure = FileFailure.Unavailable("down")
private val ENTRY: FileAttributes = FileAttributes(
    FileKind.File,
    size = 1L,
    modifiedAt = Instant.fromEpochMilliseconds(0L),
)

private fun FileSystemBuilder.scriptedOnly(scripted: ScriptedProvider) {
    mount(MEMORY) {
        provider = scripted
        isWatched = false
    }
}

private fun FileSystemBuilder.memoryAndOther() {
    mount(MEMORY) { memory() }
    mount(OTHER) { memory() }
}

private suspend fun withScope(block: suspend (CoroutineScope) -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        block(scope)
    } finally {
        scope.cancel()
    }
}

private const val BUDGET: Int = 4

private const val KATALOG_X: String = ".katalog-x"
private const val DIR_A_MD: String = "dir/a.md"
private const val DST_X: String = "dst/x"
private const val SRC_X: String = "src/x"
private const val SRC_Y: String = "src/y"

class FileSystemEdgeTest : FunSpec({
    coroutineTestScope = true

    context("an entry below a directory the provider cannot describe") {
        test("is not observed, listed, walked or refreshed") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = DIR_A_MD, text = TEXT)
            usingFiles(block = { scriptedOnly(scripted) }) { files ->
                scripted.fail(operation = "attributes", path = "dir", failure = DOWN)
                files.entry(memory(DIR_A_MD)).problem shouldBe DOWN
                files.list(memory("dir")).problem shouldBe DOWN
                files.walk(memory("dir")).onlyProblem() shouldBe DOWN
                files.refresh(memory(DIR_A_MD)).onlyEvent.shouldBeInstanceOf<FileEvent.Resynchronized>()
            }
        }
    }

    context("a listing") {
        test("refuses names that are no names and hides staged files, with or without meters") {
            val registry = meterRegistry()
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "a.md", text = TEXT)
            scripted.extra("", DirectoryEntry("..", ENTRY))
            scripted.extra("", DirectoryEntry(".katalog-staging.token.part", ENTRY))
            usingFiles(block = {
                scriptedOnly(scripted)
                meters = registry
            }) { files ->
                files.namesIn(Path.root(MEMORY)) shouldBe listOf("a.md")
                registry.sumOf("katalog.refusals", "memory", "invalid_name") shouldBe 1.0
            }
            val unmetered = ScriptedProvider()
            unmetered.extra("", DirectoryEntry("..", ENTRY))
            usingFiles(block = { scriptedOnly(unmetered) }) { files ->
                files.list(Path.root(MEMORY)).getOrThrow() shouldBe emptyList()
            }
        }
    }

    context("a move within a mount") {
        test("keeps the snapshot in step whether it knows the source and the target or not") {
            usingFiles { files ->
                listOf(SRC_X, SRC_Y, "loose/z", "loose/w").forEach { name -> files.writeText(memory(name), TEXT) }
                files.createDirectory(memory("dst")).getOrThrow()
                files.list(memory("src")).getOrThrow()
                files.list(memory("dst")).getOrThrow()
                files.move(source = memory(SRC_X), target = memory(DST_X)).getOrThrow()
                files.move(source = memory(SRC_Y), target = memory("far/y")).getOrThrow()
                files.move(source = memory("loose/z"), target = memory("dst/z")).getOrThrow()
                files.move(source = memory("loose/w"), target = memory("far/w")).getOrThrow()
                files.snapshot.find(memory(DST_X)).shouldNotBeNull()
                files.snapshot.find(memory("dst/z")).shouldNotBeNull()
                files.snapshot.find(memory(SRC_Y)).shouldBeNull()
                files.snapshot.find(memory("far/w")).shouldBeNull()
            }
        }

        test("replaces a known entry it moves over") {
            usingFiles { files ->
                files.writeText(memory(SRC_X), TEXT)
                files.writeText(memory(DST_X), "old")
                files.list(memory("src")).getOrThrow()
                files.list(memory("dst")).getOrThrow()
                files.move(source = memory(SRC_X), target = memory(DST_X), isOverwriting = true).getOrThrow()
                val listed = files.list(memory("dst")).getOrThrow()
                val only = listed.single()
                only.attributes.size shouldBe TEXT.length.toLong()
                files.readText(memory(DST_X)).getOrThrow() shouldBe TEXT
            }
        }
    }

    context("a move across mounts") {
        test("refuses a taken target and rolls back a copy that failed") {
            usingFiles(block = { memoryAndOther() }) { files ->
                files.writeText(memory("a"), TEXT)
                files.writeText(other("a"), TEXT)
                files.move(source = memory("a"), target = other("a")).problem shouldBe FileFailure.AlreadyExists
            }
            val scripted = ScriptedProvider()
            scripted.fail(operation = "write", path = "tree/b.md", failure = FileFailure.Locked)
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) {
                    provider = scripted
                    isWatched = false
                }
            }) { files ->
                files.writeText(memory("tree/a.md"), TEXT)
                files.writeText(memory("tree/b.md"), TEXT)
                files.move(source = memory("tree"), target = other("tree")).incomplete
                files.exists(memory("tree/a.md")).getOrThrow() shouldBe true
            }
        }

        test("keeps a source that vanished before it was verified") {
            val scripted = ScriptedProvider()
            scripted.memory.put(path = "a.md", text = TEXT)
            scripted.failAfter(operation = "attributes", path = "a.md", calls = 3, failure = FileFailure.NotFound)
            usingFiles(block = {
                mount(MEMORY) {
                    provider = scripted
                    isWatched = false
                }
                mount(OTHER) { memory() }
            }) { files ->
                val failure = files.move(source = memory("a.md"), target = other("a.md")).incomplete
                failure.failures.map { found -> found.failure } shouldContain FileFailure.Unavailable(
                    "the source changed while it was moved",
                )
            }
        }

        test("never moves into or out of an archive") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(LineArchiveOpener())
            }) { files ->
                files.write(memory("a.arc"), archiveOf("x" to TEXT)).getOrThrow()
                files.writeText(memory("b"), TEXT)
                val outOf = files.move(source = Path.parse("memory://a.arc!/x"), target = memory("c"))
                outOf.shouldBeInstanceOf<FileResult.Failure>()
                val into = files.move(source = memory("b"), target = Path.parse("memory://a.arc!/y"))
                into.shouldBeInstanceOf<FileResult.Failure>()
            }
        }
    }

    context("a path outside every mount") {
        test("is neither read nor copied to") {
            usingFiles { files ->
                files.writeText(memory("a"), TEXT)
                files.read(Path.parse("nowhere://a")).onlyProblem() shouldBe FileFailure.NotMounted
                val copied = files.copy(source = memory("a"), target = Path.parse("nowhere://a"))
                copied.shouldBeInstanceOf<FileResult.Failure>()
            }
        }
    }

    context("an archive") {
        test("is refreshed, watched and observed again at its root") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(LineArchiveOpener())
            }) { files ->
                files.write(memory("a.arc"), archiveOf("x" to TEXT, "dir/f" to TEXT)).getOrThrow()
                val root = Path.parse("memory://a.arc!/")
                files.refresh(root).shouldBeInstanceOf<FileResult.Success<*>>()
                files.watch(root).shouldBeInstanceOf<FileResult.Success<*>>()
                files.entry(root).getOrThrow()
                files.entry(root).getOrThrow().isDirectory shouldBe true
                files.stat(Path.parse("memory://missing.arc!/x!/y")).problem shouldBe FileFailure.NotFound
                files.stat(Path.parse("memory://a.arc!/dir!/y")).problem shouldBe
                    FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
            }
        }
    }

    context("the parent of an entry") {
        test("is null at a root and once the mount is gone") {
            usingFiles { files ->
                files.writeText(memory("a/b"), TEXT)
                files.parentOf(Path.root(MEMORY)).shouldBeNull()
                val entry = files.entry(memory("a/b")).getOrThrow()
                entry.parent.shouldNotBeNull()
                files.unmount(MEMORY) shouldBe true
                entry.parent.shouldBeNull()
                entry.children().shouldBeNull()
            }
        }
    }

    context("a refresh") {
        test("stops at the deepest level of its mount") {
            val provider = memoryProvider()
            provider.put(path = "a/b/c/d", text = TEXT)
            usingFiles(block = {
                mount(MEMORY) {
                    memory(provider)
                    limits { maxDepth = 2 }
                }
            }) { files ->
                files.refresh(Path.root(MEMORY), isRecursive = true).getOrThrow()
                files.snapshot.find(memory("a/b/c")).shouldNotBeNull()
                files.snapshot.find(memory("a/b/c/d")).shouldBeNull()
            }
        }

        test("tells that the file system closed while it waited") {
            usingFiles(block = { mount(MEMORY) { provider = HangingProvider() } }) { files ->
                val pending = async(start = CoroutineStart.UNDISPATCHED) { files.refresh(Path.root(MEMORY)) }
                yield()
                files.close()
                pending.await().problem.shouldBeInstanceOf<FileFailure.Unavailable>()
            }
        }
    }

    context("a walk") {
        test("stops at its deepest level") {
            usingFiles { files ->
                files.writeText(memory("a/b/c"), TEXT)
                val walked = files.walk(Path.root(MEMORY), maxDepth = 1).values()
                walked.map { entry -> entry.name } shouldBe listOf("a")
            }
        }

        test("stops once when several directories run past its budget") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxOperationEntries = BUDGET }
                }
            }) { files ->
                listOf("a/x/1", "b/y/1", "c/z/1").forEach { name -> files.writeText(memory(name), TEXT) }
                val failures = files.walk(Path.root(MEMORY)).problems()
                failures.single().shouldBeInstanceOf<FileFailure.Incomplete>()
            }
        }
    }

    context("the health") {
        test("degrades after too many failed calls") {
            usingFiles(block = { mount(MEMORY) { provider = FailingProvider(DOWN) } }) { files ->
                repeat(FAULTS) { files.stat(memory("a")) }
                files.check() shouldBe Health.degraded(ReasonCode.ThresholdCrossed)
            }
        }
    }

    context("a read") {
        test("ends with the caller that cancels it") {
            usingFiles(block = { mount(MEMORY) { provider = HangingProvider() } }) { files ->
                val job = launch(start = CoroutineStart.UNDISPATCHED) { files.read(memory("a")).toList() }
                yield()
                job.cancelAndJoin()
                job.isCancelled shouldBe true
            }
        }

        test("contains a cancellation of the provider itself") {
            usingFiles(block = { mount(MEMORY) { provider = CancellingProvider() } }) { files ->
                val problem = files.read(memory("a")).onlyProblem()
                problem.shouldBeInstanceOf<FileFailure.Failed>()
            }
        }
    }

    context("the events") {
        test("declare their topic, skip a topic nobody consumes and count what the bus rejects") {
            withScope { scope ->
                val bus = testEventBus(scope)
                usingFiles(block = {
                    mount(MEMORY) { memory() }
                    events = bus
                }) { files ->
                    files.stat(memory(KATALOG_X))
                    (FileSystemEvent.TOPIC in bus) shouldBe true
                }
            }
            withScope { scope ->
                val registry = meterRegistry()
                val bus = testEventBus(scope)
                bus.declare(FileSystemEvent.TOPIC) { bufferCapacity = 1 }
                bus[FileSystemEvent.TOPIC].consume("slow") { handle { awaitCancellation() } }
                usingFiles(block = {
                    mount(MEMORY) { memory() }
                    events = bus
                    meters = registry
                }) { files ->
                    repeat(EVENTS) { withPrincipal(principal("ada")) { files.stat(memory(KATALOG_X)) } }
                    checkNotNull(registry.gaugeOf("katalog.rejected_events")) shouldBeGreaterThan 0.0
                }
            }
            withScope { scope ->
                val bus = testEventBus(scope)
                bus.declare(FileSystemEvent.TOPIC) { bufferCapacity = 1 }
                bus[FileSystemEvent.TOPIC].consume("slow") { handle { awaitCancellation() } }
                usingFiles(block = {
                    mount(MEMORY) { memory() }
                    events = bus
                }) { files ->
                    repeat(EVENTS) { files.stat(memory(KATALOG_X)).shouldBeInstanceOf<FileResult.Failure>() }
                }
            }
        }
    }

    context("a drive of a file mount") {
        test("is recorded below the root of the mount") {
            usingFiles(block = { mount(Scheme.FILE) { memory() } }) { files ->
                files.writeText(Path.parse("file:///C:/a.txt"), TEXT).getOrThrow()
                files.namesIn(Path.parse("file:///C:")) shouldBe listOf("a.txt")
                files.parentOf(Path.parse("file:///C:")).shouldBeNull()
            }
        }
    }

    context("a mount") {
        test("is refused for a taken scheme and past the most mounts") {
            usingFiles { files ->
                files.mount(MEMORY) { memory() }.shouldBeInstanceOf<FileResult.Failure>()
                val added = (1 until FileSystemLimits.MAX_MOUNTS).map { index ->
                    files.mount(Scheme.of("m$index")) { memory() }
                }
                added.all { result -> result is FileResult.Success } shouldBe true
                files.mount(Scheme.of("past")) { memory() }.shouldBeInstanceOf<FileResult.Failure>()
            }
        }

        test("counts a breach of its confinement") {
            val registry = meterRegistry()
            usingFiles(
                block = {
                    mount(MEMORY) { provider = FailingProvider(FileFailure.ConfinementBreach) }
                    meters = registry
                },
            ) { files ->
                files.stat(memory("a"))
                registry.sumOf("katalog.refusals", "memory", "confinement") shouldBe 1.0
            }
        }

        test("renames an entry only by its case under an insensitive mount") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    caseSensitivity = CaseSensitivity.Insensitive
                }
            }) { files ->
                files.writeText(memory("A"), TEXT)
                files.list(Path.root(MEMORY)).getOrThrow()
                files.move(source = memory("A"), target = memory("a")).getOrThrow()
                files.namesIn(Path.root(MEMORY)) shouldBe listOf("a")
            }
        }

        test("equals the mount of the same scheme only") {
            usingFiles(block = { memoryAndOther() }) { files ->
                files.mount(MEMORY) shouldBe files.mount(MEMORY)
                (files.mount(MEMORY) == files.mount(OTHER)) shouldBe false
            }
        }
    }
})
