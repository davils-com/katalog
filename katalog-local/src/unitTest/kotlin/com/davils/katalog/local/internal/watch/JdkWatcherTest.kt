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

package com.davils.katalog.local.internal.watch

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.watch.fixture.FakeWatchServiceApi
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.milliseconds

private const val CAP: Int = 4
private const val DOCS: String = "docs"

private fun FakeWatchServiceApi.signal(names: List<String>, vararg events: RawWatchEvent, isValid: Boolean = true) {
    signals.addLast(HostResult.Ok(WatchSignal(tokenOf(names), events.toList(), isValid)))
}

private fun started(api: FakeWatchServiceApi, cap: Int = CAP): JdkWatcher {
    val started = JdkWatcher.start(api, cap, PathStyle.Posix)
    return started.value()
}

class JdkWatcherTest : FunSpec({
    context("starting") {
        test("registers the root and every directory below it") {
            val api = FakeWatchServiceApi()
            api.directories.addAll(listOf(listOf(DOCS), listOf(DOCS, "a"), listOf("other")))

            val watcher = started(api)

            api.registered.values.toSet() shouldBe setOf(emptyList(), listOf(DOCS), listOf(DOCS, "a"), listOf("other"))
            watcher.coverage shouldBe WatchCoverage.Full
            watcher.watched shouldBe CAP
        }

        test("covers only a part beyond the cap or when a directory cannot be listed or registered") {
            val capped = FakeWatchServiceApi()
            capped.directories.addAll(listOf(listOf("a"), listOf("b")))
            val unlisted = FakeWatchServiceApi()
            unlisted.isListingRefused = true
            val refused = FakeWatchServiceApi()
            refused.directories.add(listOf("a"))
            refused.refused.add(listOf("a"))

            started(capped, cap = 2).coverage shouldBe WatchCoverage.Partial
            started(unlisted).coverage shouldBe WatchCoverage.Partial
            started(refused).coverage shouldBe WatchCoverage.Partial
        }

        test("fails and closes the service when the root cannot be registered") {
            val api = FakeWatchServiceApi()
            api.refused.add(emptyList())

            JdkWatcher.start(api, CAP, PathStyle.Posix).failure() shouldBe HostFailure.Limit
            api.isClosed shouldBe true
        }

        test("skips directories whose names are invalid or staging names") {
            val api = FakeWatchServiceApi()
            api.directories.addAll(listOf(listOf(ReservedNames.staging("x")), listOf("bad\u0001")))

            started(api).watched shouldBe 1
        }
    }

    context("polling") {
        test("turns events into hints and watches a new directory") {
            val api = FakeWatchServiceApi()
            val watcher = started(api)
            api.directories.add(listOf(DOCS))
            api.signal(
                emptyList(),
                RawWatchEvent(RawWatchEvent.Kind.Created, DOCS),
                RawWatchEvent(RawWatchEvent.Kind.Created, "file"),
                RawWatchEvent(RawWatchEvent.Kind.Modified, "file"),
                RawWatchEvent(RawWatchEvent.Kind.Deleted, "file"),
                RawWatchEvent(RawWatchEvent.Kind.Modified, ReservedNames.staging("x")),
                RawWatchEvent(RawWatchEvent.Kind.Modified, null),
            )

            watcher.poll(10.milliseconds).value() shouldBe listOf(
                WatchHint(WatchKind.Created, listOf(DOCS), isDirectory = true),
                WatchHint(WatchKind.Created, listOf("file"), isDirectory = false),
                WatchHint(WatchKind.Modified, listOf("file")),
                WatchHint(WatchKind.Removed, listOf("file")),
            )
            api.registered.values.contains(listOf(DOCS)) shouldBe true
        }

        test("reports an overflow, forgets a removed directory and ignores an unknown key") {
            val api = FakeWatchServiceApi()
            api.directories.add(listOf(DOCS))
            val watcher = started(api)
            val docs = api.tokenOf(listOf(DOCS))
            api.signal(listOf(DOCS), RawWatchEvent(RawWatchEvent.Kind.Overflow, null))
            api.signal(emptyList(), RawWatchEvent(RawWatchEvent.Kind.Deleted, DOCS))
            api.signal(listOf(DOCS), RawWatchEvent(RawWatchEvent.Kind.Modified, "x"), isValid = false)

            watcher.poll(10.milliseconds).value() shouldBe listOf(WatchHint(WatchKind.Overflow, listOf(DOCS)))
            watcher.poll(10.milliseconds).value() shouldBe listOf(WatchHint(WatchKind.Removed, listOf(DOCS)))
            api.cancelled shouldBe listOf(docs)
            watcher.poll(10.milliseconds).value() shouldBe emptyList()
            watcher.poll(10.milliseconds).value() shouldBe emptyList()
        }

        test("forgets the directory of a key that is no longer valid") {
            val api = FakeWatchServiceApi()
            api.directories.add(listOf(DOCS))
            val watcher = started(api)
            api.signal(listOf(DOCS), RawWatchEvent(RawWatchEvent.Kind.Modified, "x"), isValid = false)

            watcher.poll(10.milliseconds).value() shouldBe listOf(WatchHint(WatchKind.Modified, listOf(DOCS, "x")))
            watcher.watched shouldBe 1
        }

        test("reports a failed poll and closes the service") {
            val api = FakeWatchServiceApi()
            val watcher = started(api)
            api.signals.addLast(HostFailure.Closed.failed())

            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Closed
            watcher.close()
            api.isClosed shouldBe true
        }
    }
})
