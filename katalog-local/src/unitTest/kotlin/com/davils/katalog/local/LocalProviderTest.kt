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
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import com.davils.katalog.local.internal.provider.ProviderFailures
import com.davils.katalog.local.internal.watch.RawWatchEvent
import com.davils.katalog.local.internal.watch.WatchSignal
import com.davils.katalog.local.internal.watch.fixture.FakeWatchServiceApi
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first

private const val HELLO_SIZE: Long = 5

private val A: RelativePath = RelativePath.parse("a.md")
private val ONE: RelativePath = RelativePath.parse("one")

private fun seeded(disk: MemoryDisk = MemoryDisk()): MemoryDisk {
    val root = disk.root(posixRoot)
    disk.file(root, "a.md", content = "hello")
    disk.directory(root, "one")
    return disk
}

class LocalProviderTest : FunSpec({
    context("the session") {
        test("opens the disk once and answers unavailable once it is closed") {
            val disk = seeded()
            val provider = Platforms.provider(Platforms.of(disk))

            provider.attributes(A).valueOf().size shouldBe HELLO_SIZE
            provider.attributes(ONE).valueOf().size shouldBe 0L
            disk.count(DiskCall.OpenRoot) shouldBe 1
            provider.close()

            provider.isClosed shouldBe true
            provider.attributes(A).failureOf() shouldBe ProviderFailures.closed
        }

        test("falls back to the next disk when the first cannot serve the root") {
            val unsupported = MemoryDisk()
            unsupported.fail(DiskCall.OpenRoot, HostFailure.Unsupported)
            val provider = Platforms.provider(Platforms.of(unsupported, seeded()))

            provider.attributes(A).valueOf().size shouldBe HELLO_SIZE
        }

        test("answers unsupported when no disk serves the root") {
            val unsupported = MemoryDisk()
            unsupported.fail(DiskCall.OpenRoot, HostFailure.Unsupported)
            val alone = Platforms.provider(Platforms.of(unsupported))
            val windows = Platforms.provider(Platforms.of(seeded())) {
                style = PathStyle.Windows
                root = windowsRoot
            }

            alone.attributes(A).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Read)
            windows.attributes(A).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Read)
        }
    }

    context("moving") {
        test("refuses a target inside the source or the root itself") {
            val provider = Platforms.provider(Platforms.of(seeded()))

            val inside = provider.move(source = ONE, target = RelativePath.parse("one/two"), isOverwriting = false)
            val onto = provider.move(source = A, target = RelativePath.EMPTY, isOverwriting = false)

            inside.failureOf() shouldBe FileFailure.TargetInsideSource
            onto.failureOf() shouldBe FileFailure.TargetInsideSource
        }
    }

    context("the owner") {
        test("is unsupported when the disk names none") {
            val disk = seeded()
            disk.owner = null
            val provider = Platforms.provider(Platforms.of(disk))

            provider.owner(A).failureOf() shouldBe FileFailure.Unsupported(FileOperation.Read)
            provider.owner(RelativePath.parse("missing")).failureOf() shouldBe FileFailure.NotFound
        }
    }

    context("watching") {
        test("forwards what the watcher of the disk reports") {
            val api = FakeWatchServiceApi()
            val provider = Platforms.provider(Platforms.of(seeded()) { HostResult.Ok(api) }) {
                watcher = WatcherPreference.Jdk
            }
            val hints = provider.watch().valueOf()
            val created = RawWatchEvent(RawWatchEvent.Kind.Created, "b.md")
            api.signals.addLast(HostResult.Ok(WatchSignal(api.tokenOf(emptyList()), listOf(created), isValid = true)))
            api.signals.addLast(HostFailure.Closed.failed())

            hints.first() shouldBe ProviderHint.Touched(RelativePath.parse("b.md"))
        }

        test("answers unavailable when no watcher can start") {
            val provider = Platforms.provider(Platforms.of(seeded()) { HostFailure.Io.failed() }) {
                watcher = WatcherPreference.Jdk
            }

            provider.watch().failureOf() shouldBe FileFailure.Unavailable(ProviderFailures.NO_WATCH)
        }
    }
})
