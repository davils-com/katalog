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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.local.fixture.RecordingLogger
import com.davils.katalog.local.fixture.loggingTo
import com.davils.katalog.local.fixture.missingFailure
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val LOCK_RELEASE_FAILED: String =
    "A lock of the disk could not be released; later failures of locks of this provider are not logged"
private const val FAILURE_KEY: String = "katalog.host.failure"

class LocalLockTest : FunSpec({
    context("releasing") {
        test("tells the first lock that fails to release once per provider and releases every lock") {
            val logger = RecordingLogger()
            val log = LocalLog(loggingTo(logger))
            val failure = missingFailure()
            val closed = mutableListOf<LocalLock>()
            val locks = List(2) {
                LocalLock(
                    isShared = false,
                    log = log,
                    released = { throw failure },
                    closed = { lock -> closed += lock },
                )
            }

            locks.forEach { lock ->
                lock.release()
                lock.release()
            }

            locks.map { lock -> lock.isHeld } shouldBe listOf(false, false)
            closed shouldBe locks
            val failed = logger.single(LOCK_RELEASE_FAILED)
            failed.level shouldBe LogLevel.Warn
            failed.logger shouldBe "katalog.local"
            failed.text(FAILURE_KEY) shouldBe "NotFound"
            log.failureCount shouldBe 0L
        }

        test("happens once, whether the lock is released or closed first") {
            val released = mutableListOf<Boolean>()
            val closed = mutableListOf<LocalLock>()
            val log = LocalLog(loggingTo(RecordingLogger()))
            val first = LocalLock(
                isShared = true,
                log = log,
                released = { released += true },
                closed = { lock -> closed += lock },
            )
            val second = LocalLock(
                isShared = true,
                log = log,
                released = { released += true },
                closed = { lock -> closed += lock },
            )

            first.release()
            first.close()
            second.close()
            second.release()

            first.isShared shouldBe true
            released.size shouldBe 1
            closed shouldBe listOf(first, second)
        }
    }
})
