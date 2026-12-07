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

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.BrokenLogger
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.fixture.ReenteringLogger
import com.davils.katalog.core.fixture.ThrowingProvider
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.other
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.internal.log.FileSystemLog
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.readText
import com.davils.katalog.core.writeText
import com.davils.kore.core.principal.principal
import com.davils.kore.core.principal.withPrincipal
import com.davils.kore.kheck.Logger
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.coroutines.cancellation.CancellationException

private const val TEXT: String = "hello"
private const val BROKEN: String = "broken"
private const val RESERVED: String = ".katalog-x"
private const val DENIED: String = "An operation was denied"
private const val CHILDREN: Long = 6L
private const val HOSTILE_LENGTH: Int = 256

private suspend fun operateWith(logger: Logger): Long {
    var failures = 0L
    usingFiles(block = {
        mount(MEMORY) { memory() }
        mount(OTHER) { provider = FailingProvider(FileFailure.ConfinementBreach) }
        logging = loggingTo(logger)
    }) { files ->
        files.writeText(memory("a"), TEXT).getOrThrow()
        files.readText(memory("a")).getOrThrow() shouldBe TEXT
        files.stat(memory(RESERVED)).problem.shouldBeInstanceOf<FileFailure.AccessDenied>()
        files.stat(other("x")).problem shouldBe FileFailure.ConfinementBreach
        files.mount(OTHER) { memory() }.problem.shouldBeInstanceOf<FileFailure.Unavailable>()
        currentCoroutineContext().isActive shouldBe true
        failures = files.loggingFailures
    }
    return failures
}

class LoggingSafetyTest : FunSpec({
    coroutineTestScope = true

    test("a logger that throws changes no operation and is counted") {
        operateWith(BrokenLogger { IllegalStateException(BROKEN) }) shouldBeGreaterThan 0L
    }

    test("a logger that throws a cancellation never cancels the caller and is counted") {
        operateWith(BrokenLogger { CancellationException("foreign") }) shouldBeGreaterThan 0L
    }

    test("a logger that fails to make its children is counted once per child and asked nothing more") {
        val logger = BrokenLogger(isChildBroken = true) { IllegalStateException(BROKEN) }
        operateWith(logger) shouldBe CHILDREN
    }

    test("a provider that throws on close is detached whatever the logger does") {
        usingFiles(block = {
            mount(MEMORY) { memory() }
            mount(OTHER) { provider = ThrowingProvider() }
            logging = loggingTo(BrokenLogger { IllegalStateException(BROKEN) })
        }) { files ->
            files.unmount(OTHER) shouldBe true
            files.mount(OTHER) shouldBe null
        }
    }

    test("text of a caller is bounded and appears in fields only") {
        val logger = RecordingLogger()
        val hostile = "a".repeat(HOSTILE_LENGTH)
        usingFiles(block = {
            mount(MEMORY) { memory() }
            logging = loggingTo(logger) { arePrincipalsLogged = true }
        }) { files ->
            withPrincipal(principal(hostile)) { files.stat(memory(RESERVED)) }
        }
        val denied = logger.single(DENIED)
        denied.text("enduser.id") shouldBe hostile.take(FileSystemLogging.MAXIMUM_TEXT_LENGTH)
    }

    test("a record written from inside a logger on the same thread is skipped") {
        var log: FileSystemLog? = null
        val logger = ReenteringLogger { log }
        val made = FileSystemLog(loggingTo(logger))
        log = made
        repeat(2) {
            made.access.denied(
                scheme = MEMORY,
                operation = FileOperation.Read,
                refusal = AccessRefusal.ReservedName,
                principal = null,
            )
        }
        logger.recorded shouldBe listOf(DENIED, DENIED)
        made.writer.failureCount shouldBe 0L
    }

    test("the resilience of every mount logs to its own child of the logger") {
        val logger = RecordingLogger()
        usingFiles(block = {
            mount(MEMORY) { memory() }
            logging = loggingTo(logger) { failures = FailureLogging.Full }
        }) { files ->
            files.loggingFailures shouldBe 0L
        }
        logger.made shouldBe listOf(
            "katalog.mounts",
            "katalog.watchers",
            "katalog.access",
            "katalog.appends",
            "katalog.health",
            "katalog.resilience",
        )
    }
})
