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

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.testing.FakeWatchProvider
import com.davils.kollect.core.health.HealthStatus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlin.time.Duration.Companion.seconds

private const val ATTEMPTS: Int = 3
private const val TEXT: String = "hello"

private fun FileSystemBuilder.watched(fake: FakeWatchProvider, attempts: Int = ATTEMPTS) {
    mount(MEMORY) { provider = fake }
    hintCapacity = 1
    watcherBackoff {
        initial = 1.seconds
        maximum = 10.seconds
        maxConsecutiveFailures = attempts
    }
}

private const val STARTS: Int = 4

class FileSystemWatchTest : FunSpec({
    coroutineTestScope = true

    context("a watcher") {
        test("gives up after too many failed starts and leaves the mount usable") {
            val fake = FakeWatchProvider()
            repeat(ATTEMPTS) { fake.failNextStart(FileFailure.Unavailable("no watch")) }
            usingFiles(block = { watched(fake) }) { files ->
                val failed = files.mount(MEMORY)?.watcherState?.first { state -> state is WatcherState.Failed }
                failed shouldBe WatcherState.Failed("unavailable")
                fake.starts shouldBe ATTEMPTS
                files.check().status shouldBe HealthStatus.Degraded
                files.stat(Path.root(MEMORY)).shouldBeInstanceOf<FileResult.Success<*>>()
            }
        }

        test("starts again after a failed start, a failed watch and an ended watch") {
            val fake = FakeWatchProvider()
            fake.failNextStart(FileFailure.Unavailable("no watch"))
            usingFiles(block = { watched(fake, attempts = ATTEMPTS + 2) }) { files ->
                val state = files.mount(MEMORY)?.watcherState
                state?.first { candidate -> candidate == WatcherState.Watching && fake.isWatching }
                fake.fail(IllegalStateException("crash"))
                state?.first { candidate ->
                    (candidate as? WatcherState.Restarting)?.cause == "illegal_state_exception"
                }
                state?.first { candidate -> candidate == WatcherState.Watching && fake.isWatching }
                fake.end()
                state?.first { candidate -> candidate is WatcherState.Restarting }
                state?.first { candidate -> candidate == WatcherState.Watching && fake.isWatching }
                fake.starts shouldBe STARTS
                files.unmount(MEMORY)
                state?.value shouldBe WatcherState.Stopped
            }
        }

        test("folds hints into refreshes") {
            val fake = FakeWatchProvider()
            val memory = fake.delegate as MemoryProvider
            usingFiles(block = { watched(fake) }) { files ->
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching && fake.isWatching }
                val created = async(start = CoroutineStart.UNDISPATCHED) {
                    files.changes.first { batch -> memory("outside.md") in batch.paths }
                }
                memory.put(path = "outside.md", text = TEXT)
                fake.emit(ProviderHint.Touched(RelativePath.EMPTY))
                val batch = created.await()
                batch.events.single().shouldBeInstanceOf<FileEvent.Created>()
            }
        }

        test("lists everything again after its hints overflowed") {
            val fake = FakeWatchProvider()
            val memory = fake.delegate as MemoryProvider
            usingFiles(block = { watched(fake) }) { files ->
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching && fake.isWatching }
                val resynchronised = async(start = CoroutineStart.UNDISPATCHED) {
                    files.changes.first { batch -> memory("deep/a/b.md") in batch.paths }
                }
                memory.put(path = "deep/a/b.md", text = TEXT)
                repeat(ATTEMPTS) { fake.emit(ProviderHint.Touched(RelativePath.parse("x"))) }
                fake.emit(ProviderHint.Moved(from = RelativePath.parse("a/b"), to = RelativePath.parse("c/d")))
                resynchronised.await().origin shouldBe ChangeOrigin.Resynchronization
            }
        }
    }

    context("the memory provider") {
        test("tells its own writes to the file system") {
            val memory = memoryProvider()
            usingFiles(block = { mount(MEMORY) { provider = memory } }) { files ->
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching }
                files.list(Path.root(MEMORY))
                val created = async(start = CoroutineStart.UNDISPATCHED) {
                    files.changes.first { batch -> memory("seen.md") in batch.paths }
                }
                memory.put(path = "seen.md", text = TEXT)
                created.await().events.any { event -> event is FileEvent.Created } shouldBe true
            }
        }
    }
})
