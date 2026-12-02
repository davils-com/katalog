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
import com.davils.katalog.core.access.FileAccess
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.incomplete
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.onlyEvent
import com.davils.katalog.core.fixture.onlyProblem
import com.davils.katalog.core.fixture.other
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.fixture.values
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.ProviderCapability
import com.davils.kollect.core.health.Health
import com.davils.kollect.core.health.HealthStatus
import com.davils.kollect.core.health.ReasonCode
import com.davils.kore.core.principal.principal
import com.davils.kore.core.principal.withPrincipal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val TEXT: String = "hello"
private const val README: String = "docs/readme.md"
private const val MORE: String = "more"

private const val CALLS: Int = 32
private const val APPENDED_SIZE: Long = 9L

private const val A_B_C_MD: String = "a/b/c.md"
private const val COPY_MD: String = "copy.md"
private const val MISSING: String = "missing"
private const val NONE_X: String = "none://x"
private const val OUTSIDE_MD: String = "outside.md"
private const val TREE_A_B_MD: String = "tree/a/b.md"

class FileSystemTest : FunSpec({
    coroutineTestScope = true

    context("reading and writing") {
        test("writes a text and reads it back") {
            usingFiles { files ->
                files.writeText(memory(README), TEXT).getOrThrow().size shouldBe TEXT.length.toLong()
                files.readText(memory(README)).getOrThrow() shouldBe TEXT
                val bytes = files.readBytes(memory(README), offset = 1L, length = 2L)
                bytes.getOrThrow() shouldBe "el".encodeToByteString()
                files.stat(memory(README)).getOrThrow().kind shouldBe FileKind.File
                files.exists(memory(README)).getOrThrow() shouldBe true
                files.exists(memory(MISSING)).getOrThrow() shouldBe false
                val appended = files.write(memory(README), MORE.encodeToByteString(), WriteMode.Append)
                appended.getOrThrow().size shouldBe APPENDED_SIZE
            }
        }

        test("reports the failure of a read") {
            usingFiles { files ->
                files.readText(memory(MISSING)).problem shouldBe FileFailure.NotFound
                files.read(memory(MISSING)).onlyProblem() shouldBe FileFailure.NotFound
                files.exists(Path.parse(NONE_X)).problem shouldBe FileFailure.NotMounted
                shouldThrow<IllegalArgumentException> { files.read(memory(README), offset = -1L) }
                shouldThrow<IllegalArgumentException> { files.read(memory(README), length = -1L) }
            }
        }

        test("lists a directory and records it in the snapshot") {
            usingFiles { files ->
                files.writeText(memory(README), TEXT)
                files.list(Path.root(MEMORY))
                files.createDirectory(memory("docs/empty")).getOrThrow().isDirectory shouldBe true
                val entries = files.list(memory("docs")).getOrThrow()
                entries.map { entry -> entry.name } shouldBe listOf("empty", "readme.md")
                entries.first().isDirectory shouldBe true
                entries.last().isFile shouldBe true
                val snapshot = files.snapshot
                snapshot.find(memory(README))?.run { attributes.size } shouldBe TEXT.length.toLong()
                val children = snapshot.root(MEMORY)?.children()
                children?.map { entry -> entry.name } shouldBe listOf("docs")
                snapshot.roots.map { entry -> entry.path } shouldBe listOf(Path.root(MEMORY))
                val wrongKind = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
                files.list(memory(README)).problem shouldBe wrongKind
            }
        }

        test("records the entry of a path with the directories above it") {
            usingFiles { files ->
                files.writeText(memory(A_B_C_MD), TEXT)
                val entry = files.entry(memory(A_B_C_MD)).getOrThrow()
                entry.isValid shouldBe true
                entry.parent?.path shouldBe memory("a/b")
                val grandparent = entry.parent?.parent
                grandparent?.parent?.path shouldBe Path.root(MEMORY)
                entry.toString() shouldBe "FileEntry(\"memory://a/b/c.md\", File, stamp=${entry.modificationStamp})"
                entry shouldBe files.snapshot.find(memory(A_B_C_MD))
                entry.hashCode() shouldBe files.snapshot.find(memory(A_B_C_MD)).hashCode()
                entry.children() shouldBe null
                files.entry(memory(MISSING)).problem shouldBe FileFailure.NotFound
                files.entry(Path.root(MEMORY)).getOrThrow().isDirectory shouldBe true
            }
        }

        test("writes only if the snapshot still holds the stamp it was handed") {
            usingFiles { files ->
                files.writeText(memory(README), TEXT)
                val stamp = files.entry(memory(README)).getOrThrow().modificationStamp
                files.writeText(memory(README), MORE, ifUnchanged = stamp).getOrThrow()
                val conflict = files.writeText(memory(README), TEXT, ifUnchanged = stamp).problem
                conflict.shouldBeInstanceOf<FileFailure.Conflict>()
                val unknown = files.writeText(memory("new.md"), TEXT, ifUnchanged = ModificationStamp(1L)).problem
                unknown shouldBe FileFailure.Conflict(ModificationStamp(1L), null)
            }
        }
    }

    context("mounting") {
        test("attaches, describes and detaches a mount") {
            usingFiles { files ->
                val mount = files.mount(MEMORY)
                mount?.scheme shouldBe MEMORY
                mount?.capabilities shouldBe ProviderCapability.entries.toSet()
                mount?.isReadOnly shouldBe false
                mount?.caseSensitivity shouldBe CaseSensitivity.Sensitive
                mount?.limits shouldBe files.configuration.limits
                mount?.access shouldBe FileAccess.ALLOW_ALL
                mount?.watcherState shouldNotBe null
                mount shouldBe files.mount(MEMORY)
                mount?.equals(MORE) shouldBe false
                mount.hashCode() shouldBe files.mount(MEMORY).hashCode()
                checkNotNull(mount).toString() shouldBe "Mount(memory, readOnly=false)"
                mount.configuration.toString() shouldBe "MountConfiguration(memory, isReadOnly=false, isWatched=true)"
                files.mount(OTHER) { provider = memoryProvider() }.getOrThrow().scheme shouldBe OTHER
                files.mounts.map { attached -> attached.scheme } shouldBe listOf(MEMORY, OTHER)
                files.unmount(OTHER) shouldBe true
                files.unmount(OTHER) shouldBe false
                files.mount(OTHER) shouldBe null
                files.toString() shouldBe "FileSystem(mounts=[memory], isClosed=false)"
            }
        }

        test("refuses a taken scheme and more mounts than the limit") {
            usingFiles(block = {}) { files ->
                repeat(FileSystemLimits.MAX_MOUNTS) { index ->
                    files.mount(Scheme.of("m$index")) { memory() }.getOrThrow()
                }
                val taken = files.mount(Scheme.of("m0")) { memory() }
                taken.problem.shouldBeInstanceOf<FileFailure.Unavailable>()
                val extra = files.mount(Scheme.of("extra")) { memory() }
                extra.problem.shouldBeInstanceOf<FileFailure.Unavailable>()
            }
        }

        test("refuses to change a read-only mount") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    isReadOnly = true
                }
            }) { files ->
                val refused = files.writeText(memory(README), TEXT).problem
                refused shouldBe FileFailure.AccessDenied(FileOperation.Write, AccessRefusal.ReadOnlyMount)
                files.stat(Path.root(MEMORY)).getOrThrow().isDirectory shouldBe true
            }
        }

        test("refuses every reserved name") {
            usingFiles { files ->
                val refused = files.stat(memory(".katalog-staging.x.part")).problem
                refused shouldBe FileFailure.AccessDenied(FileOperation.Read, AccessRefusal.ReservedName)
            }
        }

        test("checks the access rules with the principal of the caller") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    access {
                        isAllowedByDefault = false
                        role("writer") { allow("**") }
                    }
                }
            }) { files ->
                files.writeText(memory(README), TEXT).problem shouldBe
                    FileFailure.AccessDenied(FileOperation.Write, AccessRefusal.NoMatchingAllow)
                withPrincipal(principal("ada", "writer")) { files.writeText(memory(README), TEXT).getOrThrow() }
            }
        }

        test("is closed for good") {
            usingFiles { files ->
                files.close()
                files.close()
                files.isClosed shouldBe true
                files.stat(memory(README)).problem.shouldBeInstanceOf<FileFailure.Unavailable>()
                files.mount(OTHER) { memory() }.problem.shouldBeInstanceOf<FileFailure.Unavailable>()
                files.check() shouldBe Health.down(ReasonCode.StateMatched)
                files.changes.toList() shouldBe emptyList()
                files.refresh(Path.root(MEMORY)).problem.shouldBeInstanceOf<FileFailure.Unavailable>()
            }
        }
    }

    context("deleting, copying and moving") {
        test("deletes an entry and a whole tree") {
            usingFiles { files ->
                files.writeText(memory(TREE_A_B_MD), TEXT)
                files.writeText(memory("tree/c.md"), TEXT)
                files.delete(memory("tree")).problem shouldBe FileFailure.NotEmpty
                files.delete(memory("tree"), isRecursive = true).getOrThrow()
                files.exists(memory("tree")).getOrThrow() shouldBe false
                files.delete(memory("tree"), isRecursive = true).problem shouldBe FileFailure.NotFound
            }
        }

        test("copies a file and a tree within and across mounts") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { memory() }
            }) { files ->
                files.writeText(memory(TREE_A_B_MD), TEXT)
                files.createSymbolicLink(memory("tree/link"), "a/b.md")
                files.copy(source = memory(TREE_A_B_MD), target = memory(COPY_MD)).getOrThrow()
                files.readText(memory(COPY_MD)).getOrThrow() shouldBe TEXT
                files.copy(source = memory("tree"), target = other("tree")).getOrThrow().isDirectory shouldBe true
                files.readText(other(TREE_A_B_MD)).getOrThrow() shouldBe TEXT
                files.readLink(other("tree/link")).getOrThrow() shouldBe "a/b.md"
                val source = memory(TREE_A_B_MD)
                files.copy(source = source, target = memory(COPY_MD)).problem shouldBe FileFailure.AlreadyExists
                files.copy(source = source, target = memory(COPY_MD), isOverwriting = true).getOrThrow()
                val inside = files.copy(source = memory("tree"), target = memory("tree/inside"))
                inside.problem shouldBe FileFailure.TargetInsideSource
                files.copy(source = memory(MISSING), target = memory("x")).incomplete
            }
        }

        test("reports every failure of a copy and removes what it copied") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) {
                    memory()
                    access { deny("tree/a/**", FileOperation.Write) }
                }
            }) { files ->
                files.writeText(memory(TREE_A_B_MD), TEXT)
                files.writeText(memory("tree/c.md"), TEXT)
                val failure = files.copy(source = memory("tree"), target = other("tree")).incomplete
                failure.failures.single().path shouldBe other(TREE_A_B_MD)
                failure.rollback shouldBe Rollback.Completed
                files.exists(other("tree")).getOrThrow() shouldBe false
            }
        }

        test("moves within a mount in one step and across mounts by a verified copy") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { memory() }
            }) { files ->
                files.writeText(memory("a.md"), TEXT)
                files.list(Path.root(MEMORY))
                files.move(source = memory("a.md"), target = memory("b.md")).getOrThrow()
                files.snapshot.find(memory("b.md")) shouldNotBe null
                files.move(source = memory("b.md"), target = other("c.md")).getOrThrow()
                files.readText(other("c.md")).getOrThrow() shouldBe TEXT
                files.exists(memory("b.md")).getOrThrow() shouldBe false
                val inside = files.move(source = other("c.md"), target = other("c.md/inside"))
                inside.problem shouldBe FileFailure.TargetInsideSource
                files.move(source = memory(MISSING), target = other("x")).problem shouldBe FileFailure.NotFound
                files.move(source = other("c.md"), target = memory("missing/../c.md")).getOrThrow()
            }
        }

        test("rolls a failed move across mounts back") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) {
                    memory()
                    access { deny("tree/b.md", FileOperation.Write) }
                }
            }) { files ->
                files.writeText(memory("tree/a.md"), TEXT)
                files.writeText(memory("tree/b.md"), TEXT)
                val failure = files.move(source = memory("tree"), target = other("tree")).incomplete
                failure.rollback shouldBe Rollback.Completed
                files.exists(other("tree")).getOrThrow() shouldBe false
                files.exists(memory("tree/a.md")).getOrThrow() shouldBe true
            }
        }

        test("reports a deletion it could not finish") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    access { deny("tree/keep.md", FileOperation.Delete) }
                }
            }) { files ->
                files.writeText(memory("tree/keep.md"), TEXT)
                files.writeText(memory("tree/drop.md"), TEXT)
                val failure = files.delete(memory("tree"), isRecursive = true).incomplete
                failure.completed shouldBe 1
                failure.rollback shouldBe Rollback.NotPossible
                files.exists(memory("tree/drop.md")).getOrThrow() shouldBe false
            }
        }
    }

    context("locks, permissions and links") {
        test("locks and releases an entry") {
            usingFiles { files ->
                files.writeText(memory(README), TEXT)
                val lock = files.lock(memory(README)).getOrThrow()
                lock.isHeld shouldBe true
                lock.isShared shouldBe false
                lock.path shouldBe memory(README)
                lock.toString() shouldBe "FileLock(\"memory://docs/readme.md\", isShared=false, isHeld=true)"
                files.lock(memory(README), timeout = Duration.ZERO).problem shouldBe FileFailure.Locked
                lock.release()
                lock.isHeld shouldBe false
                val shared = files.lock(memory(README), isShared = true, timeout = 1.seconds)
                shared.getOrThrow().release()
                shouldThrow<IllegalArgumentException> { files.lock(memory(README), timeout = (-1).seconds) }
                shouldThrow<IllegalArgumentException> {
                    files.lock(memory(README), timeout = FileSystemLimits.HARD_TIMEOUT + 1.seconds)
                }
            }
        }

        test("reads and changes permissions and owners") {
            usingFiles { files ->
                files.writeText(memory(README), TEXT)
                files.list(memory("docs"))
                files.setPermissions(memory(README), FilePermissions.OWNER_ONLY).getOrThrow()
                files.permissions(memory(README)).getOrThrow() shouldBe FilePermissions.OWNER_ONLY
                files.owner(memory(README)).getOrThrow().user shouldBe "katalog"
                val found = files.snapshot.find(memory(README))
                found?.run { attributes.permissions } shouldBe FilePermissions.OWNER_ONLY
            }
        }

        test("creates and reads links and refuses a target that is too long") {
            usingFiles { files ->
                files.createSymbolicLink(memory("link"), README).getOrThrow().isSymbolicLink shouldBe true
                files.readLink(memory("link")).getOrThrow() shouldBe README
                val longest = "a".repeat(FileSystemLimits.MAX_LINK_TARGET_LENGTH)
                files.createSymbolicLink(memory("longest"), longest).getOrThrow()
                val tooLong = files.createSymbolicLink(memory("long"), longest + "a")
                tooLong.problem.shouldBeInstanceOf<FileFailure.LimitExceeded>()
            }
        }

        test("answers unsupported where the provider lacks a capability") {
            usingFiles(block = { mount(MEMORY) { provider = FailingProvider(FileFailure.NotFound) } }) { files ->
                val results = listOf(
                    files.writeText(memory("a"), TEXT),
                    files.createDirectory(memory("a")),
                    files.lock(memory("a")),
                    files.permissions(memory("a")),
                    files.setPermissions(memory("a"), FilePermissions.NONE),
                    files.owner(memory("a")),
                    files.createSymbolicLink(memory("a"), "b"),
                    files.readLink(memory("a")),
                    files.delete(memory("a")),
                )
                results.forEach { result -> result.problem.shouldBeInstanceOf<FileFailure.Unsupported>() }
                val moved = files.move(source = memory("a"), target = memory("b"))
                moved.problem shouldBe FileFailure.Unsupported(FileOperation.Move)
            }
        }
    }

    context("walking") {
        test("walks a tree level by level and emits what the glob matches") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                ignore { name("ignored") }
            }) { files ->
                files.writeText(memory(A_B_C_MD), TEXT)
                files.writeText(memory("a/d.txt"), TEXT)
                files.writeText(memory("a/ignored/e.md"), TEXT)
                val walked = files.walk(memory("a"), Glob.parse("**/*.md")).values()
                val matched = walked.map { entry -> entry.path }
                matched shouldBe listOf(memory(A_B_C_MD))
                val shallow = files.walk(memory("a"), maxDepth = 1).values()
                shallow.map { entry -> entry.name } shouldBe listOf("b", "d.txt")
                files.walk(memory(MISSING)).onlyProblem() shouldBe FileFailure.NotFound
                shouldThrow<IllegalArgumentException> { files.walk(memory("a"), maxDepth = 0) }
            }
        }
    }

    context("changes") {
        test("tell a watcher what changed below its path") {
            usingFiles { files ->
                files.createDirectory(memory("docs"))
                val watching = files.watch(memory("docs")).getOrThrow()
                val batch = async(start = CoroutineStart.UNDISPATCHED) {
                    watching.first { candidate -> memory(README) in candidate.paths }
                }
                yield()
                files.writeText(memory(README), TEXT)
                batch.await().paths shouldContain memory(README)
                files.watch(Path.parse(NONE_X)).problem shouldBe FileFailure.NotMounted
            }
        }

        test("refresh what changed behind the back of the file system") {
            val provider = memoryProvider()
            usingFiles(block = {
                mount(MEMORY) {
                    memory(provider)
                    isWatched = false
                }
            }) { files ->
                files.list(Path.root(MEMORY))
                provider.put(path = OUTSIDE_MD, text = TEXT)
                val created = files.refresh(Path.root(MEMORY)).getOrThrow()
                created.events.map { event -> event::class.simpleName } shouldBe listOf("Created")
                provider.put(path = OUTSIDE_MD, text = MORE)
                files.refresh(memory(OUTSIDE_MD)).onlyEvent.shouldBeInstanceOf<FileEvent.ContentChanged>()
                provider.put(path = "deep/er/file.md", text = TEXT)
                val refreshed = files.refresh(Path.root(MEMORY), isRecursive = true).getOrThrow()
                refreshed.paths shouldContain memory("deep/er/file.md")
                provider.delete(RelativePath.parse(OUTSIDE_MD))
                files.refresh(Path.root(MEMORY)).onlyEvent.shouldBeInstanceOf<FileEvent.Deleted>()
                files.refresh(Path.parse(NONE_X)).problem shouldBe FileFailure.NotMounted
            }
        }
    }

    context("health") {
        test("is up while the file system works") {
            usingFiles { files ->
                files.check().status shouldBe HealthStatus.Up
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching }
            }
        }

        test("is degraded when most recent operations fail") {
            usingFiles(
                block = { mount(MEMORY) { provider = FailingProvider(FileFailure.Unavailable("down")) } },
            ) { files ->
                repeat(CALLS) { files.stat(memory("a")) }
                files.check().status shouldBe HealthStatus.Degraded
            }
        }
    }
})
