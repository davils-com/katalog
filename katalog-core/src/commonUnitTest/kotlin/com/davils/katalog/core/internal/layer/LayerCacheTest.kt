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

package com.davils.katalog.core.internal.layer

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.fixture.ThrowingProvider
import com.davils.katalog.core.fixture.loggingTo
import com.davils.katalog.core.internal.log.LogWriter
import com.davils.katalog.core.internal.log.MountLog
import com.davils.katalog.core.limit.ArchiveLimits
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.Instant

private val FIRST: Path = Path.parse("memory://a.zip")
private val SECOND: Path = Path.parse("memory://b.zip")
private val THIRD: Path = Path.parse("memory://c.zip")
private val OLD: FileAttributes = FileAttributes(FileKind.File, 1L, Instant.fromEpochMilliseconds(0L))
private val NEW: FileAttributes = FileAttributes(FileKind.File, 2L, Instant.fromEpochMilliseconds(0L))

private fun opening(into: MutableList<MemoryProvider>): suspend () -> ProviderResult<FileProvider> = {
    val provider = memoryProvider()
    into += provider
    ProviderResult.Success(provider)
}

private const val ARCHIVE_CLOSE_FAILED: String =
    "An archive failed to close; later failures of archives of this file system are not logged"

private val THROWING: suspend () -> ProviderResult<FileProvider> = { ProviderResult.Success(ThrowingProvider()) }

private suspend fun LayerCache.throwing(path: Path, attributes: FileAttributes): Lease =
    acquire(path = path, attributes = attributes, parent = null, open = THROWING).lease()

private fun cacheOf(maxOpen: Int): LayerCache = LayerCache(maxOpen, MountLog(LogWriter(FileSystemLogging.None), null))

private fun ProviderResult<Lease>.lease(): Lease = (this as ProviderResult.Success).value

private suspend fun LayerCache.leased(
    path: Path,
    attributes: FileAttributes,
    opened: MutableList<MemoryProvider>,
    parent: Lease? = null,
): Lease = acquire(path = path, attributes = attributes, parent = parent, open = opening(opened)).lease()

class LayerCacheTest : FunSpec({
    context("leasing") {
        test("reuses an open layer and opens a changed one again") {
            val cache = cacheOf(maxOpen = 2)
            val opened = mutableListOf<MemoryProvider>()
            val first = cache.leased(FIRST, OLD, opened)
            val again = cache.leased(FIRST, OLD, opened)
            again.provider shouldBe first.provider
            first.release()
            again.release()
            again.release()
            cache.leased(FIRST, NEW, opened).release()
            opened.size shouldBe 2
            opened.first().isClosed shouldBe true
        }

        test("closes an evicted layer only once its last lease is released") {
            val cache = cacheOf(maxOpen = 1)
            val opened = mutableListOf<MemoryProvider>()
            val held = cache.leased(FIRST, OLD, opened)
            cache.leased(SECOND, OLD, opened).release()
            opened.first().isClosed shouldBe false
            held.release()
            opened.first().isClosed shouldBe true
        }

        test("releases the lease of the parent with its layer") {
            val cache = cacheOf(maxOpen = 1)
            val opened = mutableListOf<MemoryProvider>()
            val parent = cache.leased(FIRST, OLD, opened)
            val child = cache.leased(path = SECOND, attributes = OLD, opened = opened, parent = parent)
            opened.first().isClosed shouldBe false
            child.release()
            cache.close()
            opened.all { provider -> provider.isClosed } shouldBe true
        }

        test("reports an opening that fails or throws and refuses after it was closed") {
            val cache = cacheOf(maxOpen = 1)
            cache.acquire(FIRST, OLD, parent = null) { ProviderResult.Failure(FileFailure.Corrupt("bad")) } shouldBe
                ProviderResult.Failure(FileFailure.Corrupt("bad"))
            val thrown = cache.acquire(FIRST, OLD, parent = null) { throw IllegalStateException("broken") }
            (thrown as ProviderResult.Failure).failure.shouldBeInstanceOf<FileFailure.Failed>()
            cache.close()
            val opened = mutableListOf<MemoryProvider>()
            cache.acquire(path = FIRST, attributes = OLD, parent = null, open = opening(opened)) shouldBe
                ProviderResult.Failure(FileFailure.Unavailable("the archive was closed"))
            opened.single().isClosed shouldBe true
        }
    }

    context("parents and followers") {
        test("release the lease of a parent that a cached layer does not need") {
            val cache = cacheOf(maxOpen = 4)
            val opened = mutableListOf<MemoryProvider>()
            val parent = cache.leased(FIRST, OLD, opened)
            val child = cache.leased(path = SECOND, attributes = OLD, opened = opened, parent = parent)
            val again = cache.leased(FIRST, OLD, opened)
            val reused = cache.leased(path = SECOND, attributes = OLD, opened = opened, parent = again)
            reused.provider shouldBe child.provider
            opened.size shouldBe 2
        }

        test("release the lease of a parent of a follower and of a failed opening") {
            val cache = cacheOf(maxOpen = 4)
            val opened = mutableListOf<MemoryProvider>()
            val parent = cache.leased(FIRST, OLD, opened)
            val gate = CompletableDeferred<Unit>()
            coroutineScope {
                val leader = async(start = CoroutineStart.UNDISPATCHED) {
                    cache.acquire(SECOND, OLD, parent = parent) {
                        gate.await()
                        opening(opened)()
                    }
                }
                val follower = async(start = CoroutineStart.UNDISPATCHED) {
                    val held = cache.leased(FIRST, OLD, opened)
                    cache.acquire(path = SECOND, attributes = OLD, parent = held, open = opening(opened))
                }
                gate.complete(Unit)
                val led = leader.await().lease()
                led.provider shouldBe follower.await().lease().provider
            }
            val failed = cache.acquire(
                THIRD,
                OLD,
                parent = parent,
            ) { ProviderResult.Failure(FileFailure.Corrupt("bad")) }
            failed.shouldBeInstanceOf<ProviderResult.Failure>()
        }

        test("evict the oldest layer nobody holds") {
            val cache = cacheOf(maxOpen = 1)
            val opened = mutableListOf<MemoryProvider>()
            cache.leased(FIRST, OLD, opened).release()
            cache.leased(SECOND, OLD, opened)
            opened.first().isClosed shouldBe true
        }
    }

    context("the source of an archive") {
        test("refuses a negative range") {
            val source = HostArchiveSource(FIRST, OLD, ArchiveLimits.DEFAULT) { _, _ -> emptyFlow() }
            shouldThrow<IllegalArgumentException> { source.read(offset = -1L, length = 1L) }
            shouldThrow<IllegalArgumentException> { source.read(offset = 0L, length = -1L) }
            source.toString() shouldBe "HostArchiveSource(size=1)"
        }
    }

    context("a layer that fails to close") {
        test("is logged once, whether it is evicted, released or stale") {
            val logger = RecordingLogger()
            val writer = LogWriter(loggingTo(logger))
            val cache = LayerCache(maxOpen = 1, log = MountLog(writer, writer.notesOrNull()))
            cache.throwing(FIRST, OLD).release()
            val held = cache.throwing(SECOND, OLD)
            cache.throwing(THIRD, OLD).release()
            held.release()
            cache.throwing(THIRD, NEW).release()
            logger.messages shouldBe listOf(ARCHIVE_CLOSE_FAILED)
            writer.failureCount shouldBe 0L
        }
    }
})
