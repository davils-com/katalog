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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.fixture.ThrowingArchives
import com.davils.katalog.core.fixture.ThrowingLocks
import com.davils.katalog.core.fixture.ThrowingProvider
import com.davils.katalog.core.fixture.archiveOf
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.readText
import com.davils.katalog.core.write
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

private const val MOUNTS: String = "katalog.mounts"
private const val ATTACHED: String = "A mount was attached"
private const val DETACHED: String = "A mount was detached"
private const val CREATED: String = "A file system was created"
private const val CLOSED: String = "A file system was closed"
private const val REFUSED: String = "A mount could not be attached"
private const val PROVIDER_CLOSE_FAILED: String = "A provider failed to close and its mount was detached without it"
private const val LOCK_RELEASE_FAILED: String =
    "A lock of a provider failed to release; later failures of locks on this mount are not logged"
private const val ARCHIVE_CLOSE_FAILED: String =
    "An archive failed to close; later failures of archives of this file system are not logged"
private const val SCHEME: String = "katalog.scheme"
private const val FAILURE_TYPE: String = "error.type"
private const val README: String = "readme.md"
private const val THIRD: String = "third"
private const val MEMORY_NAME: String = "memory"
private const val OTHER_NAME: String = "other"
private const val ILLEGAL_STATE: String = "IllegalStateException"

private fun withReadme(): MemoryProvider {
    val provider = memoryProvider()
    provider.put(path = README, text = README)
    return provider
}

class MountLoggingTest : FunSpec({
    coroutineTestScope = true

    test("tells the life of a file system and its mounts in order") {
        val logger = RecordingLogger()
        usingFiles(block = {
            mount(MEMORY) { memory() }
            logging = loggingTo(logger)
        }) { files ->
            val attached = files.mount(OTHER) {
                memory()
                isWatched = false
            }
            attached.getOrThrow()
            files.mount(OTHER) { memory() }
            files.unmount(OTHER)
        }
        val mounts = logger.records.filter { record -> record.logger == MOUNTS }
        mounts.map { record -> record.message to record.text(SCHEME) } shouldBe listOf(
            ATTACHED to MEMORY_NAME,
            CREATED to null,
            ATTACHED to OTHER_NAME,
            REFUSED to OTHER_NAME,
            DETACHED to OTHER_NAME,
            DETACHED to MEMORY_NAME,
            CLOSED to null,
        )
        logger.single(CREATED).number(MOUNTS) shouldBe 1L
        logger.of(ATTACHED).map { record -> record.flag("katalog.mount.watched") } shouldBe listOf(true, false)
        logger.single(REFUSED).level shouldBe LogLevel.Warn
        logger.single(REFUSED).text("katalog.failure") shouldBe "unavailable"
    }

    test("tells a provider that failed to close by the type of its failure only") {
        val logger = RecordingLogger()
        usingFiles(block = {
            mount(MEMORY) { memory() }
            mount(OTHER) { provider = ThrowingProvider() }
            logging = loggingTo(logger)
        }) { files ->
            files.unmount(OTHER) shouldBe true
        }
        val failed = logger.single(PROVIDER_CLOSE_FAILED)
        failed.level shouldBe LogLevel.Warn
        failed.text(SCHEME) shouldBe OTHER_NAME
        failed.text(FAILURE_TYPE) shouldBe ILLEGAL_STATE
        logger.records.forEach { record -> record.toString() shouldNotContain ThrowingProvider.SECRET }
    }

    test("tells a lock that failed to release once per mount and still releases it") {
        val logger = RecordingLogger()
        usingFiles(block = {
            mount(MEMORY) { provider = ThrowingLocks(withReadme()) }
            mount(OTHER) { provider = ThrowingLocks(withReadme()) }
            logging = loggingTo(logger)
        }) { files ->
            listOf(memory(README), memory(README), Path.parse("other://$README")).forEach { path ->
                val lock = files.lock(path).getOrThrow()
                lock.release()
                lock.isHeld shouldBe false
            }
            files.loggingFailures shouldBe 0L
        }
        logger.of(LOCK_RELEASE_FAILED).map { record -> record.text(SCHEME) } shouldBe listOf(MEMORY_NAME, OTHER_NAME)
        logger.of(LOCK_RELEASE_FAILED).forEach { record -> record.text(FAILURE_TYPE) shouldBe ILLEGAL_STATE }
    }

    test("tells an archive that failed to close once per file system") {
        val logger = RecordingLogger()
        usingFiles(block = {
            mount(MEMORY) { memory() }
            opener(ThrowingArchives())
            logging = loggingTo(logger)
        }) { files ->
            listOf("memory://a.bundle", "memory://b.bundle").forEach { bundle ->
                files.write(Path.parse(bundle), archiveOf("inside.md" to "x")).getOrThrow()
                files.readText(Path.parse("$bundle!/inside.md")).getOrThrow() shouldBe "x"
            }
        }
        val failed = logger.single(ARCHIVE_CLOSE_FAILED)
        failed.level shouldBe LogLevel.Warn
        failed.logger shouldBe MOUNTS
        failed.text(FAILURE_TYPE) shouldBe ILLEGAL_STATE
        logger.messages.last() shouldBe CLOSED
    }

    test("is silent about a silenced mount and complete about the others") {
        val logger = RecordingLogger()
        usingFiles(block = {
            mount(MEMORY) { memory() }
            mount(OTHER) { provider = FailingProvider(FileFailure.ConfinementBreach) }
            logging = loggingTo(logger) { silence(OTHER) }
        }) { files ->
            files.stat(Path.parse("other://x"))
            files.mount(Scheme.of(THIRD)) { provider = ThrowingProvider() }.getOrThrow()
            files.unmount(Scheme.of(THIRD))
        }
        logger.records.mapNotNull { record -> record.text(SCHEME) }.toSet() shouldBe setOf(MEMORY_NAME, THIRD)
        logger.single(CREATED).number(MOUNTS) shouldBe 2L
    }
})
