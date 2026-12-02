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

import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.mount.MountBuilder
import com.davils.katalog.core.mount.RestartBackoff
import com.davils.katalog.core.mount.RestartBackoffBuilder
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.ArchiveOpener
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.time.Duration

private val SCOPE: CoroutineScope = CoroutineScope(Job())
private val NO_OPENER: ArchiveOpener = ArchiveOpener { null }

private fun codesOf(block: FileSystemBuilder.() -> Unit): List<String> {
    val builder = FileSystemBuilder(SCOPE)
    builder.block()
    return builder.validate().violations.map { violation -> violation.code.value }
}

private fun mountCodes(block: MountBuilder.() -> Unit): List<String> {
    val builder = MountBuilder(MEMORY)
    builder.block()
    return builder.validate().violations.map { violation -> violation.code.value }
}

private const val THREE_VIOLATIONS: Int = 3
private const val SHRINKING: Double = 0.5
private const val TOO_STEEP: Double = 11.0

class FileSystemConfigurationTest : FunSpec({
    context("the file system") {
        test("accepts its defaults and every setting at its ceiling") {
            codesOf { } shouldBe emptyList()
            codesOf {
                changeBuffer = FileSystemLimits.HARD_CHANGE_BUFFER
                chunkSize = FileSystemLimits.HARD_CHUNK_SIZE
                hintCapacity = FileSystemLimits.HARD_HINT_CAPACITY
                maxSnapshotNodes = FileSystemLimits.HARD_SNAPSHOT_NODES
                refreshParallelism = FileSystemLimits.HARD_CONCURRENCY
                walkParallelism = FileSystemLimits.HARD_CONCURRENCY
                maxOpenArchives = FileSystemLimits.HARD_CONCURRENCY
                hintMaxLatency = FileSystemLimits.HARD_TIMEOUT
                repeat(FileSystemLimits.MAX_OPENERS) { opener(NO_OPENER) }
            } shouldBe emptyList()
        }

        test("refuses every setting past its ceiling") {
            val codes = codesOf {
                changeBuffer = 0
                chunkSize = FileSystemLimits.HARD_CHUNK_SIZE + 1
                hintCapacity = 0
                maxSnapshotNodes = FileSystemLimits.HARD_SNAPSHOT_NODES + 1
                refreshParallelism = 0
                walkParallelism = 0
                maxOpenArchives = 0
                hintDebounce = Duration.ZERO
                hintMaxLatency = FileSystemLimits.HARD_TIMEOUT + Duration.parse("1s")
                repeat(FileSystemLimits.MAX_OPENERS + 1) { opener(NO_OPENER) }
            }
            codes shouldContain FileSystemViolationCodes.INVALID_SETTING.value
            codes shouldContain FileSystemViolationCodes.INVALID_DURATION.value
            codes shouldContain FileSystemViolationCodes.TOO_MANY.value
        }

        test("refuses a snapshot too small for one listing and a latency shorter than the debounce") {
            codesOf { maxSnapshotNodes = 1 } shouldContain FileSystemViolationCodes.INVALID_SETTING.value
            codesOf {
                hintDebounce = Duration.parse("1s")
                hintMaxLatency = Duration.parse("500ms")
            } shouldContain FileSystemViolationCodes.INVALID_DURATION.value
        }

        test("refuses a nested declaration made twice and more mounts than the limit") {
            val codes = codesOf {
                limits { }
                limits { }
                ignore { }
                ignore { }
                watcherBackoff { }
                watcherBackoff { }
            }
            codes.size shouldBe THREE_VIOLATIONS
            codesOf {
                repeat(FileSystemLimits.MAX_MOUNTS + 1) { index ->
                    mount(Scheme.of("m$index")) { memory() }
                }
            } shouldContain FileSystemViolationCodes.TOO_MANY.value
            mountCodes {
                memory()
                access { }
                access { }
                limits { }
                limits { }
                ignore { }
                ignore { }
            }.size shouldBe THREE_VIOLATIONS
        }

        test("describes itself") {
            val builder = FileSystemBuilder(SCOPE)
            builder.mount(MEMORY) { memory() }
            builder.ignore { name(".git") }
            builder.limits { maxDepth = 2 }
            builder.watcherBackoff { maxConsecutiveFailures = 2 }
            val configuration = builder.build()
            configuration.toString() shouldBe
                "FileSystemConfiguration(mounts=[memory], openers=0, maxSnapshotNodes=500000)"
            configuration.ignore.names shouldBe listOf(".git")
            configuration.limits.maxDepth shouldBe 2
            configuration.watcherBackoff.maxConsecutiveFailures shouldBe 2
            configuration.mounts.single().isWatched shouldBe true
        }
    }

    context("a mount") {
        test("needs exactly one source") {
            mountCodes { } shouldContain FileSystemViolationCodes.MISSING_SOURCE.value
            mountCodes {
                provider = memoryProvider()
                archive(Path.parse("other://a.zip"))
            } shouldContain FileSystemViolationCodes.AMBIGUOUS_SOURCE.value
        }

        test("refuses an archive in itself or a root") {
            mountCodes {
                archive(Path.parse("memory://a.zip"))
            } shouldContain FileSystemViolationCodes.INVALID_ARCHIVE.value
            mountCodes { archive(Path.parse("other://")) } shouldContain FileSystemViolationCodes.INVALID_ARCHIVE.value
            mountCodes {
                archive(Path.parse("other://a.zip!/"))
            } shouldContain FileSystemViolationCodes.INVALID_ARCHIVE.value
            mountCodes { archive(Path.parse("other://a.zip")) } shouldBe emptyList()
        }

        test("refuses a concurrency, a timeout and patterns out of range") {
            mountCodes {
                memory()
                concurrency = FileSystemLimits.HARD_CONCURRENCY + 1
                timeout = Duration.ZERO
            }.size shouldBe 2
            mountCodes {
                memory()
                caseSensitivity = CaseSensitivity.Insensitive
                access { allow("[Z-a]") }
                ignore { glob("[Z-a]") }
            } shouldBe listOf(FileSystemViolationCodes.INVALID_GLOB.value, FileSystemViolationCodes.INVALID_GLOB.value)
        }
    }

    context("the backoff of the watchers") {
        test("refuses delays and failures out of range") {
            val builder = RestartBackoffBuilder()
            builder.initial = Duration.parse("2s")
            builder.maximum = Duration.parse("1s")
            builder.multiplier = SHRINKING
            builder.maxConsecutiveFailures = 0
            builder.validate().violations.size shouldBe THREE_VIOLATIONS
            val steep = RestartBackoffBuilder()
            steep.multiplier = TOO_STEEP
            steep.validate().violations.size shouldBe 1
            RestartBackoff.DEFAULT.toString() shouldBe
                "RestartBackoff(initial=200ms, maximum=30s, multiplier=2.0, maxConsecutiveFailures=10)"
            RestartBackoff.DEFAULT shouldBe RestartBackoffBuilder().build()
            val built = RestartBackoffBuilder().build()
            RestartBackoff.DEFAULT.hashCode() shouldBe built.hashCode()
        }
    }
})
