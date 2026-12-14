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

import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.LineArchiveOpener
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.fixture.archiveOf
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.fixture.sumOf
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.kollect.core.meterRegistry
import com.davils.konfetti.testing.EventRecorder
import com.davils.konfetti.testing.testEventBus
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes

private val DATA: Scheme = Scheme.of("data")
private const val BUNDLE: String = "memory://bundle.arc"
private const val INSIDE: String = "memory://bundle.arc!/inside.md"
private const val INSIDE_MD: String = "inside.md"
private const val CONTENT: String = "inside"
private const val SKIPPED: Int = 2
private const val EVENTS: Int = 3
private const val RECORDER: String = "recorder"
private const val REFUSALS: String = "katalog.refusals"
private const val UNSAFE_ENTRY: String = "unsafe_entry"
private const val SKIPPED_KEY: String = "katalog.archive.skipped"
private const val ENTRIES_SKIPPED: String =
    "An archive was opened with entries left out because their names are unsafe"

private suspend fun withScope(block: suspend (CoroutineScope) -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        block(scope)
    } finally {
        scope.cancel()
    }
}

class ArchiveSkipsTest : FunSpec({
    coroutineTestScope = true

    context("the entries an archive left out") {
        test("are counted on a mounted archive and reported once as an event, refusals and a debug record") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val recorder = EventRecorder<FileSystemEvent>()
                bus.declare(FileSystemEvent.TOPIC)
                bus[FileSystemEvent.TOPIC].consume(RECORDER) { handle(recorder::record) }
                val registry = meterRegistry()
                val logger = RecordingLogger()
                usingFiles(block = {
                    mount(MEMORY) { memory() }
                    opener(LineArchiveOpener(skipped = SKIPPED))
                    events = bus
                    meters = registry
                    logging = loggingTo(logger)
                }) { files ->
                    files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                    val mount = files.mount(DATA) { archive(Path.parse(BUNDLE)) }.getOrThrow()
                    files.readText(Path.parse("data://$INSIDE_MD")).getOrThrow() shouldBe CONTENT

                    mount.skippedEntries shouldBe SKIPPED
                    files.mount(MEMORY)?.skippedEntries shouldBe 0
                    registry.sumOf(REFUSALS, MEMORY.value, UNSAFE_ENTRY) shouldBe SKIPPED.toDouble()
                    val envelopes = withTimeout(1.minutes) { recorder.awaitCount(EVENTS) }
                    val payloads = envelopes.map { envelope -> envelope.payload }
                    val skipped = payloads.filterIsInstance<FileSystemEvent.EntriesSkipped>().single()
                    skipped.scheme shouldBe MEMORY
                    skipped.count shouldBe SKIPPED
                    skipped.toString() shouldBe "EntriesSkipped(memory, count=2)"
                }
                val record = logger.single(ENTRIES_SKIPPED)
                record.level shouldBe LogLevel.Debug
                record.logger shouldBe "katalog.access"
                record.text("katalog.scheme") shouldBe MEMORY.value
                record.number(SKIPPED_KEY) shouldBe SKIPPED.toLong()
            }
        }

        test("are reported once per opening of an archive a path lies in, not once per read") {
            val registry = meterRegistry()
            val logger = RecordingLogger()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(LineArchiveOpener(skipped = SKIPPED))
                meters = registry
                logging = loggingTo(logger)
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                repeat(SKIPPED) { files.readText(Path.parse(INSIDE)).getOrThrow() shouldBe CONTENT }

                registry.sumOf(REFUSALS, MEMORY.value, UNSAFE_ENTRY) shouldBe SKIPPED.toDouble()
            }
            logger.of(ENTRIES_SKIPPED).size shouldBe 1
        }

        test("are not reported for an archive that left nothing out or whose provider does not tell") {
            val registry = meterRegistry()
            val logger = RecordingLogger()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(LineArchiveOpener())
                meters = registry
                logging = loggingTo(logger)
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                val mount = files.mount(DATA) { archive(Path.parse(BUNDLE)) }.getOrThrow()

                mount.skippedEntries shouldBe 0
                registry.sumOf(REFUSALS, MEMORY.value, UNSAFE_ENTRY) shouldBe 0.0
                files.readText(Path.parse(INSIDE)).shouldBeInstanceOf<FileResult.Success<*>>()
            }
            logger.of(ENTRIES_SKIPPED).shouldBeEmpty()
        }
    }
})
