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
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.local.fixture.BrokenLogger
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.RecordingLogger
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.loggingTo
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.katalog.local.internal.provider.ProviderFailures
import com.davils.katalog.local.internal.watch.RawWatchEvent
import com.davils.katalog.local.internal.watch.WatchSignal
import com.davils.katalog.local.internal.watch.fixture.FakeWatchServiceApi
import com.davils.knot.platform.HostSystem
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val LOGGER: String = "katalog.local"
private const val SYSTEM_KEY: String = "katalog.host.system"
private const val FAILURE_KEY: String = "katalog.host.failure"
private const val KIND_KEY: String = "katalog.watcher.kind"

private const val FALLBACK: String =
    "The native watcher is not available and the JDK watcher watches instead; later watchers of this provider are " +
        "not logged about it"
private const val OPENED: String = "A watcher of the disk was opened"
private const val REFUSED: String = "A watcher of the disk could not be opened"
private const val STOPPED: String = "A watcher of the disk failed and stopped reporting changes"
private const val LOCK_RELEASE_FAILED: String =
    "A lock of the disk could not be released; later failures of locks of this provider are not logged"
private const val CLOSED: String = "A provider of the local disk was closed"

private const val HELLO_SIZE: Long = 5L

private val A: RelativePath = RelativePath.parse("a.md")

private fun seeded(): MemoryDisk {
    val disk = MemoryDisk()
    val root = disk.root(posixRoot)
    disk.file(root, "a.md", content = "hello")
    return disk
}

private suspend fun drained(api: FakeWatchServiceApi, hints: Flow<ProviderHint>) {
    coroutineScope {
        val collecting = launch { hints.collect { } }
        withTimeout(5.seconds) {
            while (api.signals.isNotEmpty()) delay(10.milliseconds)
        }
        collecting.cancelAndJoin()
    }
}

private suspend fun operated(provider: LocalProvider): Long {
    provider.attributes(A).valueOf().size shouldBe HELLO_SIZE
    val lock = provider.lock(A, isShared = false, timeout = 1.seconds).valueOf()
    lock.release()
    lock.isHeld shouldBe false
    provider.watch().failureOf() shouldBe FileFailure.Unavailable(ProviderFailures.NO_WATCH)
    provider.close()
    provider.isClosed shouldBe true
    currentCoroutineContext().isActive shouldBe true
    return provider.loggingFailures
}

private fun failing(logging: FileSystemLogging): LocalProvider {
    val disk = seeded()
    disk.fail(DiskCall.Unlock, HostFailure.Io)
    return Platforms.provider(Platforms.of(disk) { HostFailure.Io.failed() }) {
        watcher = WatcherPreference.Jdk
        this.logging = logging
    }
}

private fun failing(logger: Logger): LocalProvider = failing(loggingTo(logger))

class LocalLoggingTest : FunSpec({
    context("the watchers") {
        test("tell the first fallback from the native watcher once per provider") {
            val logger = RecordingLogger()
            val provider = Platforms.provider(Platforms.of(seeded(), system = HostSystem.MacOs)) {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }
            val linux = Platforms.provider(Platforms.of(seeded())) {
                watcher = WatcherPreference.Native
                logging = loggingTo(logger)
            }

            listOf(provider, provider, linux).forEach { watched ->
                watched.watch().failureOf() shouldBe null
            }

            val fallback = logger.single(FALLBACK)
            fallback.level shouldBe LogLevel.Warn
            fallback.logger shouldBe LOGGER
            fallback.text(SYSTEM_KEY) shouldBe "MacOs"
            fallback.text(KIND_KEY) shouldBe "Jdk"
        }

        test("tell a watcher that is opened and one that is refused") {
            val logger = RecordingLogger()
            val api = FakeWatchServiceApi()
            val opening = Platforms.provider(Platforms.of(seeded()) { HostResult.Ok(api) }) {
                watcher = WatcherPreference.Jdk
                logging = loggingTo(logger)
            }
            val refusing = Platforms.provider(Platforms.of(seeded()) { HostFailure.Io.failed() }) {
                watcher = WatcherPreference.Jdk
                logging = loggingTo(logger)
            }
            val created = RawWatchEvent(RawWatchEvent.Kind.Created, "b.md")

            val hints = opening.watch().valueOf()
            api.signals.addLast(HostResult.Ok(WatchSignal(api.tokenOf(emptyList()), listOf(created), isValid = true)))
            hints.first() shouldBe ProviderHint.Touched(RelativePath.parse("b.md"))
            refusing.watch().failureOf() shouldBe FileFailure.Unavailable(ProviderFailures.NO_WATCH)

            val opened = logger.single(OPENED)
            opened.level shouldBe LogLevel.Debug
            opened.text(KIND_KEY) shouldBe "Jdk"
            val refused = logger.single(REFUSED)
            refused.level shouldBe LogLevel.Warn
            refused.text(KIND_KEY) shouldBe "Jdk"
            refused.text(FAILURE_KEY) shouldBe "Io"
        }

        test("tell a watcher that fails while it polls, but not one that was closed") {
            val logger = RecordingLogger()
            val failing = FakeWatchServiceApi()
            val closing = FakeWatchServiceApi()
            val first = Platforms.provider(Platforms.of(seeded()) { HostResult.Ok(failing) }) {
                watcher = WatcherPreference.Jdk
                logging = loggingTo(logger)
            }
            val second = Platforms.provider(Platforms.of(seeded()) { HostResult.Ok(closing) }) {
                watcher = WatcherPreference.Jdk
                logging = loggingTo(logger)
            }
            failing.signals.addLast(HostFailure.Io.failed())
            closing.signals.addLast(HostFailure.Closed.failed())

            drained(failing, first.watch().valueOf())
            drained(closing, second.watch().valueOf())

            val stopped = logger.single(STOPPED)
            stopped.level shouldBe LogLevel.Warn
            stopped.text(KIND_KEY) shouldBe "Jdk"
            stopped.text(FAILURE_KEY) shouldBe "Io"
        }
    }

    context("the locks") {
        test("tell the first lock that fails to release once per provider and release every lock") {
            val logger = RecordingLogger()
            val disk = seeded()
            disk.fail(DiskCall.Unlock, HostFailure.Io, times = 2)
            val provider = Platforms.provider(Platforms.of(disk)) { logging = loggingTo(logger) }

            val first = provider.lock(A, isShared = false, timeout = 1.seconds).valueOf()
            first.release()
            val second = provider.lock(A, isShared = true, timeout = 1.seconds).valueOf()
            second.release()

            first.isHeld shouldBe false
            second.isHeld shouldBe false
            disk.count(DiskCall.Unlock) shouldBe 2
            val failed = logger.single(LOCK_RELEASE_FAILED)
            failed.level shouldBe LogLevel.Warn
            failed.logger shouldBe LOGGER
            failed.text(FAILURE_KEY) shouldBe "Io"
            provider.loggingFailures shouldBe 0L
        }
    }

    context("the provider") {
        test("tells its close once") {
            val logger = RecordingLogger()
            val provider = Platforms.provider(Platforms.of(seeded())) { logging = loggingTo(logger) }

            provider.close()
            provider.close()

            logger.single(CLOSED).level shouldBe LogLevel.Debug
            logger.made shouldBe listOf(LOGGER)
        }

        test("makes no logger and writes nothing without a logging") {
            val provider = failing(FileSystemLogging.None)

            provider.configuration.logging shouldBe FileSystemLogging.None
            operated(provider) shouldBe 0L
        }
    }

    context("a logger that throws") {
        test("changes no operation and is counted") {
            operated(failing(BrokenLogger { IllegalStateException("broken") })) shouldBeGreaterThan 0L
        }

        test("never cancels the caller with a cancellation and is counted") {
            operated(failing(BrokenLogger { CancellationException("foreign") })) shouldBeGreaterThan 0L
        }

        test("is counted once when it fails to make its child and asked nothing more") {
            val logger = BrokenLogger(isChildBroken = true) { IllegalStateException("broken") }

            operated(failing(logger)) shouldBe 1L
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
