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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.event.FileChangeBatch
import com.davils.katalog.core.event.FileEvent
import com.davils.katalog.core.internal.snapshot.SequenceCounter
import com.davils.katalog.core.path.Path
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield

private val ROOT: Path = Path.parse("memory://")
private val FILE: Path = Path.parse("memory://a")

private fun batch(version: Long): FileChangeBatch =
    FileChangeBatch(version, listOf(FileEvent.Deleted(version, FILE)), ChangeOrigin.Own)

private const val THIRD: Long = 3L
private const val FOURTH: Long = 4L

class EventPublisherTest : FunSpec({
    coroutineTestScope = true

    context("publishing") {
        test("tells a lagging subscriber to resynchronise before it delivers the next batch") {
            val publisher = EventPublisher(roots = { listOf(ROOT) }, sequence = SequenceCounter(), capacity = 1)
            val received = async(start = CoroutineStart.UNDISPATCHED) {
                val subscribed = publisher.subscribe({ found -> found }) { }
                subscribed.take(2).toList()
            }
            publisher.offer(batch(1L))
            publisher.offer(batch(2L))
            publisher.offer(batch(THIRD))
            publisher.offer(FileChangeBatch(version = FOURTH, events = emptyList(), origin = ChangeOrigin.Own))
            val batches = received.await()
            batches.first().origin shouldBe ChangeOrigin.Resynchronization
            batches.first().version shouldBe THIRD
            batches.last().version shouldBe 1L
            publisher.version shouldBe THIRD
        }

        test("leaves out what a filter drops and ends every flow when closed") {
            val publisher = EventPublisher(roots = { listOf(ROOT) }, sequence = SequenceCounter(), capacity = 4)
            val received = async(start = CoroutineStart.UNDISPATCHED) {
                publisher.subscribe({ found -> found.takeIf { found.version > 1L } }) { }.toList()
            }
            yield()
            publisher.offer(batch(1L))
            publisher.offer(batch(2L))
            yield()
            publisher.close()
            received.await().map { found -> found.version } shouldBe listOf(2L)
            publisher.subscribe({ found -> found }) { }.toList() shouldBe emptyList()
        }
    }

    context("a change batch") {
        test("filters the events under a path") {
            val moved = FileEvent.Moved(
                sequence = 1L,
                path = Path.parse("memory://x/a"),
                target = Path.parse("memory://y/b"),
            )
            val resync = FileEvent.Resynchronized(2L, ROOT, isRecursive = true)
            val deep = FileEvent.Deleted(3L, Path.parse("memory://y/c/d"))
            val all = FileChangeBatch(
                version = FOURTH,
                events = listOf(moved, resync, deep),
                origin = ChangeOrigin.External,
            )
            all.paths shouldBe setOf(
                Path.parse("memory://x/a"),
                Path.parse("memory://y/b"),
                ROOT,
                Path.parse("memory://y/c/d"),
            )
            all.under(Path.parse("memory://y"), isRecursive = false)?.events shouldBe listOf(moved, resync)
            all.under(Path.parse("memory://y"), isRecursive = true)?.events shouldBe listOf(moved, resync, deep)
            val batch = FileChangeBatch(version = FOURTH, events = listOf(deep), origin = ChangeOrigin.Own)
            batch.under(Path.parse("memory://z"), isRecursive = true) shouldBe null
            all.toString() shouldBe "FileChangeBatch(version=4, origin=External, events=3)"
            all.isEmpty shouldBe false
        }
    }
})
