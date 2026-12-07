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

package com.davils.katalog.core.internal.log

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.DisabledLogger
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.readText
import com.davils.katalog.core.writeText
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import kotlin.time.Duration.Companion.seconds
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val RECORDS_PER_CALL: Long = 22L
private const val OPERATIONS: Int = 50

private fun allocatedBy(run: (Int) -> Unit): Long {
    val bean = ManagementFactory.getThreadMXBean() as AllocationBean
    val thread = Thread.currentThread().threadId()
    run(WARM_UP)
    val before = bean.getThreadAllocatedBytes(thread)
    run(CALLS)
    return bean.getThreadAllocatedBytes(thread) - before
}

class LoggingCostTest : FunSpec({
    coroutineTestScope = true

    test("a disabled level costs one level check per record and allocates nothing") {
        val logger = DisabledLogger()
        val log = FileSystemLog(loggingTo(logger))
        val notes = log.writer.notesOrNull()
        val failure = FileFailure.Unavailable("down")
        val cause = IllegalStateException("failed")
        val delay = 1.seconds
        val run = { calls: Int ->
            repeat(calls) { attempt ->
                log.mounts.attached(scheme = MEMORY, isArchive = false, isWatched = true, isReadOnly = false)
                log.mounts.refused(MEMORY, failure)
                log.mounts.detached(MEMORY)
                log.mounts.providerCloseFailed(MEMORY, cause)
                log.mounts.archiveCloseFailed(cause)
                log.mounts.lockReleaseFailed(MEMORY, notes, cause)
                log.watchers.watching(MEMORY)
                log.watchers.failed(scheme = MEMORY, attempt = attempt, cause = "unavailable", delay = delay)
                log.watchers.recovered(MEMORY)
                log.watchers.gaveUp(MEMORY, cause = "unavailable")
                log.watchers.stopped(MEMORY)
                log.access.denied(
                    scheme = MEMORY,
                    operation = FileOperation.Read,
                    refusal = AccessRefusal.ReservedName,
                    principal = "ada",
                )
                log.access.exceeded(scheme = MEMORY, limit = FileLimit.FileSize, actual = 2L, allowed = 1L)
                log.access.namesRefused(MEMORY, count = 1)
                log.appends.rotated(MEMORY, keep = 1)
                log.appends.rotationFailed(MEMORY, failure)
                log.appends.closeFailed(MEMORY, notes, failure)
                log.appends.flushFailed(MEMORY, notes, failure)
                log.health.degraded()
                log.health.recovered()
                log.health.eventFailed(cause)
                log.health.eventsRejected(1L)
            }
        }
        val allocated = allocatedBy { calls ->
            logger.checks = 0L
            run(calls)
        }
        logger.checks shouldBe CALLS * RECORDS_PER_CALL
        allocated shouldBeLessThan BUDGET_BYTES
        log.writer.failureCount shouldBe 0L
    }

    test("operations that succeed never ask the logger") {
        val logger = DisabledLogger()
        usingFiles(block = {
            mount(MEMORY) {
                memory()
                isWatched = false
            }
            logging = loggingTo(logger)
        }) { files ->
            files.writeText(memory("a"), "abc").getOrThrow()
            logger.checks = 0L
            repeat(OPERATIONS) { files.readText(memory("a")).getOrThrow() }
            logger.checks shouldBe 0L
        }
    }
})
