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

import com.davils.katalog.files.FileError
import com.davils.katalog.local.fixture.DisabledLogger
import com.davils.katalog.local.fixture.loggingTo
import com.davils.katalog.local.internal.provider.WatcherKind
import com.davils.knot.platform.HostSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val RECORDS_PER_CALL: Long = 6L

private fun allocatedBy(run: (Int) -> Unit): Long {
    val bean = ManagementFactory.getThreadMXBean() as AllocationBean
    val thread = Thread.currentThread().threadId()
    run(WARM_UP)
    val before = bean.getThreadAllocatedBytes(thread)
    run(CALLS)
    return bean.getThreadAllocatedBytes(thread) - before
}

class LoggingCostTest : FunSpec({
    test("a disabled level costs one level check per record and allocates nothing") {
        val logger = DisabledLogger()
        val log = LocalLog(loggingTo(logger))
        val run = { calls: Int ->
            repeat(calls) {
                log.watcherFallback(HostSystem.MacOs)
                log.watcherOpened(WatcherKind.Jdk)
                log.watcherRefused(WatcherKind.Jdk, FileError.Failed)
                log.watcherStopped(WatcherKind.Native, FileError.LimitExceeded)
                log.lockReleaseFailed(FileError.Failed)
                log.closed()
            }
        }

        val allocated = allocatedBy { calls ->
            logger.checks = 0L
            run(calls)
        }

        logger.checks shouldBe CALLS * RECORDS_PER_CALL
        allocated shouldBeLessThan BUDGET_BYTES
        log.failureCount shouldBe 0L
    }
})
