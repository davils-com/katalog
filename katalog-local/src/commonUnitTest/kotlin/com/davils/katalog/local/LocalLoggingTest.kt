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
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.files.Change
import com.davils.katalog.files.FileException
import com.davils.katalog.local.fixture.BrokenLogger
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.RecordingLogger
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.loggingTo
import com.davils.katalog.local.fixture.missingFailure
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import com.davils.katalog.local.internal.disk.ProviderFailures
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.knot.platform.HostSystem
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val LOGGER: String = "katalog.local"
private const val SYSTEM_KEY: String = "katalog.host.system"
private const val FAILURE_KEY: String = "katalog.host.failure"
private const val KIND_KEY: String = "katalog.watcher.kind"
private const val NATIVE_KIND: String = "Native"

private const val FALLBACK: String =
    "The native watcher is not available and the disk is polled instead; later watchers of this provider are " +
        "not logged about it"
private const val OPENED: String = "A watcher of the disk was opened"
private const val REFUSED: String = "A watcher of the disk could not be opened"
private const val STOPPED: String =
    "A watcher of the disk failed; its hints end with the failure, so that the file system restarts the watch"
private const val ENDED: String =
    "A watcher of the disk ended; its hints end too, so that the file system restarts the watch"
private const val CLOSED: String = "A provider of the local disk was closed"
private const val UNCONFINED: String =
    "The disk does not confine access below the root, so every operation of this provider is refused; later " +
        "refusals are not logged"

private val A: RelativePath = RelativePath.parse(NOTES)

private val silent: Flow<Change> = flow { awaitCancellation() }

private suspend fun operated(provider: LocalProvider): Long {
    provider.attributes(A).valueOf().size shouldBe HELLO.length.toLong()
    val lock = provider.lock(A, isShared = false, timeout = 1.seconds).valueOf()
    lock.release()
    lock.isHeld shouldBe false
    provider.watch().failureOf() shouldBe FileFailure.Unavailable(ProviderFailures.NO_WATCH)
    provider.close()
    provider.isClosed shouldBe true
    currentCoroutineContext().isActive shouldBe true
    return provider.loggingFailures
}

private suspend fun failing(logging: FileSystemLogging, block: suspend (LocalProvider) -> Unit) {
    val platform = Platforms.refusingJdk(missingFailure())
    written(platform = platform, configure = {
        watcher = WatcherPreference.Jdk
        this.logging = logging
    }) { written -> block(written.provider) }
}

private suspend fun failing(logger: Logger, block: suspend (LocalProvider) -> Unit) {
    failing(loggingTo(logger), block)
}

private suspend fun awaitRecord(logger: RecordingLogger, message: String) {
    withTimeout(10.seconds) {
        while (logger.of(message).isEmpty()) delay(10.milliseconds)
    }
}

class LocalLoggingTest : FunSpec({
    context("the watchers") {
        test("tell the first fallback from the native watcher once per provider") {
            val logger = RecordingLogger()
            val polling = Platforms.of(system = HostSystem.MacOs, isNativeWatch = { false })
            val native = Platforms.of(isNativeWatch = { true })

            written(platform = polling, configure = {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }) { written ->
                written.provider.watch().failureOf() shouldBe null
                written.provider.watch().failureOf() shouldBe null
            }
            written(platform = native, configure = {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }) { written -> written.provider.watch().failureOf() shouldBe null }

            val fallback = logger.single(FALLBACK)
            fallback.level shouldBe LogLevel.Warn
            fallback.logger shouldBe LOGGER
            fallback.text(SYSTEM_KEY) shouldBe "MacOs"
            fallback.text(KIND_KEY) shouldBe "Polling"
        }

        test("tell a watcher that is opened and one that is refused") {
            val logger = RecordingLogger()
            val opening = Platforms.of(changesOf = { silent }, isNativeWatch = { true })

            written(platform = opening, configure = {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }) { written ->
                val hints = written.provider.watch().valueOf()
                val hint = coroutineScope {
                    val first = async(start = CoroutineStart.UNDISPATCHED) { hints.first() }
                    awaitRecord(logger, OPENED)
                    written.write("b.md").valueOf()
                    first.await()
                }
                hint shouldBe ProviderHint.Touched(RelativePath.parse("b.md"))
            }
            failing(logger) { provider ->
                provider.watch().failureOf() shouldBe FileFailure.Unavailable(ProviderFailures.NO_WATCH)
            }

            val opened = logger.single(OPENED)
            opened.level shouldBe LogLevel.Debug
            opened.text(KIND_KEY) shouldBe NATIVE_KIND
            val refused = logger.single(REFUSED)
            refused.level shouldBe LogLevel.Warn
            refused.text(KIND_KEY) shouldBe "Jdk"
            refused.text(FAILURE_KEY) shouldBe "NotFound"
        }

        test("tell a watcher that fails while it watches and end the hints with its failure") {
            val logger = RecordingLogger()
            val failure = missingFailure()
            val breaking = Platforms.of(changesOf = { flow { throw failure } }, isNativeWatch = { true })

            written(platform = breaking, configure = {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }) { written ->
                val hints = written.provider.watch().valueOf()

                val thrown = shouldThrow<FileException> { hints.collect { } }

                thrown.error shouldBe failure.error
            }

            val stopped = logger.single(STOPPED)
            stopped.level shouldBe LogLevel.Warn
            stopped.text(KIND_KEY) shouldBe NATIVE_KIND
            stopped.text(FAILURE_KEY) shouldBe "NotFound"
        }

        test("tell a watcher that ends while it watches and end the hints with it") {
            val logger = RecordingLogger()
            val ending = Platforms.of(changesOf = { emptyFlow() }, isNativeWatch = { true })

            written(platform = ending, configure = {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }) { written ->
                val hints = written.provider.watch().valueOf()

                withTimeout(10.seconds) { hints.collect { } }
            }

            val ended = logger.single(ENDED)
            ended.level shouldBe LogLevel.Warn
            ended.text(KIND_KEY) shouldBe NATIVE_KIND
            ended.text(FAILURE_KEY) shouldBe null
        }
    }

    context("the provider") {
        test("tells its close once") {
            val logger = RecordingLogger()

            written(configure = { logging = loggingTo(logger) }) { written ->
                written.provider.close()
                written.provider.close()
            }

            logger.single(CLOSED).level shouldBe LogLevel.Debug
            logger.made shouldBe listOf(LOGGER)
        }

        test("tells once that it refuses a disk that does not confine access") {
            val logger = RecordingLogger()
            val unconfined = Platforms.of(system = HostSystem.Windows, isAccessConfined = { false })

            written(platform = unconfined, configure = { logging = loggingTo(logger) }) { written ->
                written.provider.attributes(A).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Read)
                written.write(NOTES).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Write)
                written.content(NOTES) shouldBe HELLO
            }

            val refused = logger.single(UNCONFINED)
            refused.level shouldBe LogLevel.Warn
            refused.logger shouldBe LOGGER
            refused.text(SYSTEM_KEY) shouldBe "Windows"
        }

        test("makes no logger and writes nothing without a logging") {
            failing(FileSystemLogging.None) { provider ->
                provider.configuration.logging shouldBe FileSystemLogging.None
                operated(provider) shouldBe 0L
            }
        }
    }

    context("a logger that throws") {
        test("changes no operation and is counted") {
            failing(BrokenLogger { IllegalStateException("broken") }) { provider ->
                operated(provider) shouldBeGreaterThan 0L
            }
        }

        test("never cancels the caller with a cancellation and is counted") {
            failing(BrokenLogger { CancellationException("foreign") }) { provider ->
                operated(provider) shouldBeGreaterThan 0L
            }
        }

        test("is counted once when it fails to make its child and asked nothing more") {
            failing(BrokenLogger(isChildBroken = true) { IllegalStateException("broken") }) { provider ->
                operated(provider) shouldBe 1L
            }
        }
    }

    context("a record written from inside a logger on the same thread") {
        test("is skipped") {
            val logger = RecordingLogger()
            val log = LocalLog(loggingTo(logger))
            logger.onEmit = { log.closed() }

            log.closed()
            log.closed()

            logger.of(CLOSED).size shouldBe 2
            log.failureCount shouldBe 0L
            logger.records.filter { record -> record.message != CLOSED }.shouldBeEmpty()
        }
    }
})
