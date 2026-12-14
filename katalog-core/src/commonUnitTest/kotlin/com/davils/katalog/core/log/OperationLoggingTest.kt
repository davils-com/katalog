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

package com.davils.katalog.core.log

import com.davils.katalog.core.FileSystemBuilder
import com.davils.katalog.core.append.FlushPolicy
import com.davils.katalog.core.appender
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.FailingFlushes
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.fixture.ScriptedProvider
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.other
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.mount.WatcherState
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.writeText
import com.davils.katalog.testing.FakeWatchProvider
import com.davils.kore.core.principal.principal
import com.davils.kore.core.principal.withPrincipal
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val SCHEME: String = "katalog.scheme"
private const val CAUSE: String = "katalog.watcher.cause"
private const val DENIED: String = "An operation was denied"
private const val EXCEEDED: String = "An operation broke a limit"
private const val BREACHED: String = "An operation tried to leave its mount"
private const val LOST_TRACK: String = "A watcher lost track of changes and its mount is resynchronized"
private const val NAMES_REFUSED: String = "A listing held names that were refused"
private const val WATCHING: String = "A watcher is watching its mount"
private const val WATCHER_FAILED: String = "A watcher failed and is restarted"
private const val WATCHER_RECOVERED: String = "A watcher recovered"
private const val GAVE_UP: String = "A watcher gave up and its mount is no longer watched"
private const val STOPPED: String = "A watcher was stopped"
private const val ROTATED: String = "An appender rotated its file"
private const val ROTATION_FAILED: String = "An appender could not rotate its file"
private const val CLOSE_FAILED: String =
    "An appender could not close its file; later failures of appenders on this mount are not logged"
private const val FLUSH_FAILED: String =
    "A timed flush of an appender failed; later failures of timed flushes on this mount are not logged"
private const val DEGRADED: String = "The file system is degraded by the faults of its recent operations"
private const val HEALTHY: String = "The file system is no longer degraded"
private const val RESERVED: String = ".katalog-x"
private const val LOG: String = "logs/app.log"
private const val BREACHES: Int = 5
private const val FAULTS: Int = 16
private const val SUCCESSES: Int = 49
private const val ATTEMPTS: Int = 2
private const val BACKLOG: Int = 8
private val PATIENCE: Duration = 30.seconds
private val TICK: Duration = 10.milliseconds
private const val KEEP: Long = 5L
private const val UNAVAILABLE: String = "unavailable"

private const val FOURTH: Long = 4L

private val ENTRY: FileAttributes =
    FileAttributes(FileKind.File, size = 1L, modifiedAt = Instant.fromEpochMilliseconds(0L))

private fun FileSystemBuilder.watched(fake: FakeWatchProvider) {
    mount(MEMORY) { provider = fake }
    watcherBackoff {
        initial = 1.seconds
        maxConsecutiveFailures = ATTEMPTS
    }
}

class OperationLoggingTest : FunSpec({
    coroutineTestScope = true

    context("the access") {
        test("tells denials, broken limits, breaches and refused names at their levels") {
            val logger = RecordingLogger()
            val scripted = ScriptedProvider()
            scripted.extra("", DirectoryEntry("..", ENTRY))
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxFileSize = 1L }
                }
                mount(OTHER) { provider = FailingProvider(FileFailure.ConfinementBreach) }
                mount(Scheme.of("third")) {
                    provider = scripted
                    isWatched = false
                }
                logging = loggingTo(logger) { arePrincipalsLogged = true }
            }) { files ->
                withPrincipal(principal("ada")) { files.stat(memory(RESERVED)) }
                files.writeText(memory("a"), "ab").problem shouldBe FileFailure.LimitExceeded(
                    FileLimit.FileSize,
                    actual = 2L,
                    allowed = 1L,
                )
                repeat(BREACHES) { files.stat(other("x")) }
                files.list(Path.parse("third://"))
            }
            val denied = logger.single(DENIED)
            denied.level shouldBe LogLevel.Debug
            denied.logger shouldBe "katalog.access"
            denied.text("enduser.id") shouldBe "ada"
            denied.text("katalog.access.refusal") shouldBe "reserved_name"
            logger.single(EXCEEDED).text("katalog.limit") shouldBe "FileSize"
            logger.of(BREACHED).map { record -> record.number("katalog.occurrences") } shouldBe listOf(1L, 2L, FOURTH)
            logger.of(BREACHED).forEach { record -> record.level shouldBe LogLevel.Warn }
            logger.single(NAMES_REFUSED).number("katalog.names") shouldBe 1L
        }
    }

    context("a watcher") {
        test("tells a failed start, its recovery and its stop") {
            val logger = RecordingLogger()
            val fake = FakeWatchProvider()
            fake.failNextStart(FileFailure.Unavailable("no watch"))
            usingFiles(block = {
                watched(fake)
                logging = loggingTo(logger)
            }) { files ->
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching && fake.isWatching }
                files.unmount(MEMORY)
            }
            val watchers = logger.records.filter { record -> record.logger == "katalog.watchers" }
            watchers.map { record -> record.message } shouldBe listOf(
                WATCHER_FAILED,
                WATCHING,
                WATCHER_RECOVERED,
                STOPPED,
            )
            logger.single(WATCHING).level shouldBe LogLevel.Info
            logger.single(STOPPED).level shouldBe LogLevel.Info
            val failed = logger.single(WATCHER_FAILED)
            failed.level shouldBe LogLevel.Warn
            failed.text(SCHEME) shouldBe "memory"
            failed.number("katalog.watcher.attempt") shouldBe 1L
            failed.text(CAUSE) shouldBe UNAVAILABLE
            checkNotNull(failed.elapsed("katalog.watcher.delay")) shouldBeGreaterThan Duration.ZERO
        }

        test("tells that the provider lost track of changes and that a backlog was folded into a resynchronisation") {
            val logger = RecordingLogger()
            val fake = FakeWatchProvider()
            usingFiles(block = {
                watched(fake)
                hintCapacity = 1
                logging = loggingTo(logger)
            }) { files ->
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching && fake.isWatching }
                fake.emit(ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true))
                repeat(BACKLOG) { index -> fake.emit(ProviderHint.Touched(RelativePath.parse("f$index"))) }
                withTimeout(PATIENCE) {
                    while (logger.records.count { record -> record.message == LOST_TRACK } < 2) delay(TICK)
                }
            }
            val lost = logger.records.filter { record -> record.message == LOST_TRACK }
            lost.map { record -> record.text(CAUSE) }.toSet() shouldBe setOf("Provider", "Backlog")
            lost.forEach { record -> record.level shouldBe LogLevel.Warn }
        }

        test("tells that it gave up") {
            val logger = RecordingLogger()
            val fake = FakeWatchProvider()
            repeat(ATTEMPTS) { fake.failNextStart(FileFailure.Unavailable("no watch")) }
            usingFiles(block = {
                watched(fake)
                logging = loggingTo(logger)
            }) { files ->
                files.mount(MEMORY)?.watcherState?.first { state -> state is WatcherState.Failed }
            }
            val gaveUp = logger.single(GAVE_UP)
            gaveUp.level shouldBe LogLevel.Error
            gaveUp.text(CAUSE) shouldBe UNAVAILABLE
        }
    }

    context("an appender") {
        test("tells a rotation and a rotation that failed") {
            val logger = RecordingLogger()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                logging = loggingTo(logger)
            }) { files ->
                val opened = files.appender(memory("journal")) { rotation { maxSize = 1L } }
                val rotating = opened.getOrThrow()
                rotating.appendText("a").getOrThrow()
                rotating.appendText("b").getOrThrow()
                files.writeText(memory("logs/app.1.log/inside"), "x")
                val opening = files.appender(memory(LOG)) {
                    rotation {
                        maxSize = 1L
                        keep = 1
                    }
                }
                val blocked = opening.getOrThrow()
                blocked.appendText("a").getOrThrow()
                blocked.appendText("b").problem shouldBe FileFailure.NotEmpty
            }
            val rotated = logger.single(ROTATED)
            rotated.level shouldBe LogLevel.Info
            rotated.logger shouldBe "katalog.appends"
            rotated.number("katalog.rotation.keep") shouldBe KEEP
            val failed = logger.single(ROTATION_FAILED)
            failed.level shouldBe LogLevel.Warn
            failed.text("katalog.failure") shouldBe "not_empty"
        }

        test("tells timed flushes and closes that failed once per mount") {
            val logger = RecordingLogger()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { provider = FailingFlushes() }
                logging = loggingTo(logger)
            }) { files ->
                listOf("a.log", "b.log").forEach { name ->
                    val log = files.appender(other(name)) { flush = FlushPolicy.Every(1.seconds) }.getOrThrow()
                    log.appendText("abc").getOrThrow()
                }
                delay(2.seconds)
                files.unmount(OTHER) shouldBe true
            }
            logger.single(FLUSH_FAILED).text(SCHEME) shouldBe "other"
            logger.single(CLOSE_FAILED).text("katalog.failure") shouldBe UNAVAILABLE
        }
    }

    context("the health") {
        test("tells when the file system becomes degraded and when it recovers") {
            val logger = RecordingLogger()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { provider = FailingProvider(FileFailure.Unavailable("down")) }
                logging = loggingTo(logger)
            }) { files ->
                repeat(FAULTS) { files.stat(other("x")) }
                repeat(SUCCESSES) { files.stat(Path.root(MEMORY)) }
            }
            logger.records.filter { record -> record.logger == "katalog.health" }.map { record ->
                record.level to record.message
            } shouldBe listOf(LogLevel.Warn to DEGRADED, LogLevel.Info to HEALTHY)
        }
    }
})
