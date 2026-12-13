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

package com.davils.katalog.local.internal.log

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.files.FileError
import com.davils.katalog.local.fixture.BrokenLogger
import com.davils.katalog.local.fixture.RecordingLogger
import com.davils.katalog.local.fixture.loggingTo
import com.davils.katalog.local.internal.provider.WatcherKind
import com.davils.knot.platform.HostSystem
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val RECORDS_OF_BOTH: Int = 6
private const val FALLBACK: String =
    "The native watcher is not available and the disk is polled instead; later watchers of this provider are " +
        "not logged about it"

class LocalLogTest : FunSpec({
    context("a record written once") {
        test("is written once and never without a logging") {
            val logger = RecordingLogger()
            val log = LocalLog(loggingTo(logger))
            val silent = LocalLog(FileSystemLogging.None)

            log.watcherFallback(HostSystem.Linux)
            log.watcherFallback(HostSystem.Linux)
            silent.watcherFallback(HostSystem.Linux)
            silent.lockReleaseFailed(FileError.Failed)

            logger.of(FALLBACK).size shouldBe 1
            silent.failureCount shouldBe 0L
        }

        test("is skipped below the level of the logger and from inside a logger") {
            val quiet = RecordingLogger(threshold = LogLevel.Error)
            val logger = RecordingLogger()
            val log = LocalLog(loggingTo(logger))
            logger.onEmit = { log.lockReleaseFailed(FileError.Failed) }

            LocalLog(loggingTo(quiet)).watcherFallback(HostSystem.Linux)
            log.watcherFallback(HostSystem.Linux)

            quiet.records shouldBe emptyList()
            logger.of(FALLBACK).size shouldBe 1
            logger.records.size shouldBe 1
        }

        test("never writes a record from inside a logger or without a logging, wherever it is written") {
            val logger = RecordingLogger()
            val log = LocalLog(loggingTo(logger))
            val silent = LocalLog(FileSystemLogging.None)
            val all: (LocalLog) -> Unit = { target ->
                target.watcherOpened(WatcherKind.Native)
                target.watcherRefused(WatcherKind.Jdk, FileError.Failed)
                target.watcherStopped(WatcherKind.Polling, FileError.Failed)
                target.watcherFallback(HostSystem.Linux)
                target.lockReleaseFailed(FileError.Failed)
                target.closed()
            }
            logger.onEmit = { all(log) }

            all(log)
            all(silent)

            logger.records.size shouldBe RECORDS_OF_BOTH
            silent.failureCount shouldBe 0L
        }

        test("counts a logger that throws") {
            val log = LocalLog(loggingTo(BrokenLogger { IllegalStateException("broken") }))

            log.watcherFallback(HostSystem.Linux)
            log.closed()

            log.failureCount shouldBe 2L
        }
    }
})
