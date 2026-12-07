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
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.RecordingTracer
import com.davils.katalog.core.fixture.gaugeOf
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.sumOf
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.testing.FakeWatchProvider
import com.davils.kollect.core.meterRegistry
import com.davils.konfetti.testing.EventRecorder
import com.davils.konfetti.testing.testEventBus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val OPERATIONS: String = "katalog.operations"
private const val EVENT_COUNT: Int = 9

private suspend fun withScope(block: suspend (CoroutineScope) -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        block(scope)
    } finally {
        scope.cancel()
    }
}

private const val LARGEST: Long = 4L
private const val WRITTEN: Double = 7.0
private const val READ: Double = 3.0

private const val MEMORY_SCHEME: String = "memory"
private const val WRITE: String = "write"
private const val FOREIGN: String = "foreign"
private const val RECORDER: String = "recorder"
private const val RESERVED: String = ".katalog-x"

class TelemetryTest : FunSpec({
    coroutineTestScope = true

    context("meters and spans") {
        test("count operations, bytes, refusals, watchers and the snapshot") {
            val registry = meterRegistry()
            val tracer = RecordingTracer()
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxFileSize = LARGEST }
                }
                meters = registry
                this.tracer = tracer
            }) { files ->
                files.writeText(memory("a"), "abc")
                files.readText(memory("a"))
                files.writeText(memory("b"), "abcde")
                files.stat(memory(RESERVED))
                files.list(Path.root(MEMORY))
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching }
                registry.sumOf(OPERATIONS, MEMORY_SCHEME, WRITE, "ok") shouldBe 1.0
                registry.sumOf(OPERATIONS, MEMORY_SCHEME, WRITE, "limit_exceeded") shouldBe 1.0
                registry.sumOf("katalog.bytes", MEMORY_SCHEME, WRITE) shouldBe WRITTEN
                registry.sumOf("katalog.bytes", MEMORY_SCHEME, "read") shouldBe READ
                registry.sumOf("katalog.refusals", MEMORY_SCHEME, "denied") shouldBe 1.0
                registry.sumOf("katalog.refusals", MEMORY_SCHEME, "limit") shouldBe 1.0
                registry.gaugeOf("katalog.watchers", "watching") shouldBe 1.0
                registry.gaugeOf("katalog.snapshot.nodes") shouldBe 2.0
                tracer.spans.first() shouldBe "katalog.operation Ok [katalog.scheme=memory, " +
                    "katalog.operation=write, katalog.outcome=ok]"
            }
        }
    }

    context("events") {
        test("reach the topic of the event bus") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val recorder = EventRecorder<FileSystemEvent>()
                bus.declare(FileSystemEvent.TOPIC)
                bus[FileSystemEvent.TOPIC].consume(RECORDER) { handle(recorder::record) }
                val fake = FakeWatchProvider()
                fake.failNextStart(FileFailure.Unavailable("no watch"))
                usingFiles(block = {
                    mount(MEMORY) {
                        memory()
                        limits { maxFileSize = 1L }
                    }
                    mount(OTHER) { provider = fake }
                    events = bus
                    watcherBackoff {
                        maxConsecutiveFailures = 2
                        initial = 1.seconds
                    }
                }) { files ->
                    files.writeText(memory("a"), "ab")
                    files.stat(memory(RESERVED))
                    files.mount(OTHER)?.watcherState?.first { state -> state == WatcherState.Watching }
                    files.mount(Scheme.of("third")) { provider = FailingProvider(FileFailure.ConfinementBreach) }
                    files.stat(Path.parse("third://x"))
                    files.unmount(OTHER)
                    val names = withTimeout(
                        1.minutes,
                    ) { recorder.awaitCount(EVENT_COUNT) }.map { envelope -> envelope.payload::class.simpleName }
                    names shouldContain "MountAttached"
                    names shouldContain "LimitExceeded"
                    names shouldContain "AccessDenied"
                    names shouldContain "WatcherFailed"
                    names shouldContain "WatcherRecovered"
                    names shouldContain "ConfinementBreached"
                    names shouldContain "MountDetached"
                }
            }
        }

        test("never end an operation through a cancellation thrown on the way to the bus") {
            withScope { scope ->
                val bus = testEventBus(scope) { enrich { throw CancellationException(FOREIGN) } }
                bus.declare(FileSystemEvent.TOPIC)
                bus[FileSystemEvent.TOPIC].consume(RECORDER) { handle { } }
                usingFiles(block = {
                    mount(MEMORY) {
                        memory()
                        limits { maxFileSize = 1L }
                    }
                    events = bus
                }) { files ->
                    files.writeText(memory("a"), "ab").problem.shouldBeInstanceOf<FileFailure.LimitExceeded>()
                    files.stat(memory(RESERVED)).problem.shouldBeInstanceOf<FileFailure.AccessDenied>()
                    currentCoroutineContext().isActive shouldBe true
                }
            }
        }

        test("are values that show no path") {
            val scheme = MEMORY
            listOf(
                FileSystemEvent.MountAttached(scheme, isArchive = false),
                FileSystemEvent.MountDetached(scheme),
                FileSystemEvent.WatcherFailed(scheme, attempt = 1, cause = "ended"),
                FileSystemEvent.WatcherRecovered(scheme),
                FileSystemEvent.WatcherGivenUp(scheme, cause = "ended"),
                FileSystemEvent.AccessDenied(
                    scheme = scheme,
                    operation = FileOperation.Read,
                    refusal = AccessRefusal.ReservedName,
                    principal = "ada",
                ),
                FileSystemEvent.LimitExceeded(scheme = scheme, limit = FileLimit.FileSize, actual = 2L, allowed = 1L),
                FileSystemEvent.ConfinementBreached(scheme, FileOperation.Read),
                FileSystemEvent.Rotated(scheme),
            ).map { event -> event.toString() } shouldBe listOf(
                "MountAttached(memory, isArchive=false)",
                "MountDetached(memory)",
                "WatcherFailed(memory, attempt=1, cause=ended)",
                "WatcherRecovered(memory)",
                "WatcherGivenUp(memory, cause=ended)",
                "AccessDenied(memory, Read, ReservedName)",
                "LimitExceeded(memory, FileSize, actual=2, allowed=1)",
                "ConfinementBreached(memory, Read)",
                "Rotated(memory)",
            )
        }
    }
})
