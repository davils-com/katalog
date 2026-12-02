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

package com.davils.katalog.web

import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.getOrNull
import com.davils.katalog.web.internal.ObservedChange
import com.davils.katalog.web.internal.OpfsSeams
import com.davils.katalog.web.internal.fixture.BrowserTab
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.yield
import kotlinx.io.bytestring.encodeToByteString

private const val LIMIT: Long = 1L shl 20
private const val LONG_NAME_LENGTH: Int = 250
private const val LONG_DEPTH: Int = 17

private val A: RelativePath = RelativePath.parse("a.md")
private val B: RelativePath = RelativePath.parse("b.md")
private val HELLO = "hello".encodeToByteString()

private suspend fun OpfsProvider.put(path: RelativePath) {
    write(path = path, chunks = flowOf(HELLO), mode = WriteMode.Replace, maxSize = LIMIT)
}

private suspend fun OpfsProvider.hintWhile(action: suspend () -> Unit): ProviderHint = coroutineScope {
    val hints = checkNotNull(watch().getOrNull())
    val hint = async(start = CoroutineStart.UNDISPATCHED) { hints.first() }
    yield()
    action()
    hint.await()
}

class OpfsHintsTest : FunSpec({
    context("the hints of other tabs") {
        test("tell a watching tab about a write") {
            val first = BrowserTab()
            val writer = first.provider()
            val watcher = first.sharing().provider()

            watcher.hintWhile { writer.put(A) } shouldBe ProviderHint.Touched(A)
        }

        test("tell a watching tab about a move") {
            val first = BrowserTab()
            val writer = first.provider()
            val watcher = first.sharing().provider()
            writer.put(A)

            watcher.hintWhile { writer.move(source = A, target = B, isOverwriting = false) } shouldBe
                ProviderHint.Moved(from = A, to = B)
        }

        test("fall back to a resynchronization for a path too long to broadcast") {
            val first = BrowserTab()
            val writer = first.provider()
            val watcher = first.sharing().provider()
            val long = RelativePath.of(List(LONG_DEPTH) { index -> "$index".padEnd(LONG_NAME_LENGTH, 'n') })

            watcher.hintWhile { writer.put(long) } shouldBe ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true)
        }

        test("are not sent when broadcasting is off") {
            val tab = BrowserTab()
            val provider = opfsProvider {
                isBroadcasting = false
                seams = OpfsSeams(backend = tab.opfs, locks = tab.locks, broadcast = tab.hub, observers = tab.observers)
            }

            provider.put(A)
            tab.hub.posted.shouldBeEmpty()
        }
    }

    context("the observer of the browser") {
        test("reports what it observes while the provider is watched") {
            val tab = BrowserTab()
            val provider = tab.provider()

            provider.hintWhile {
                tab.observers.emit(
                    ObservedChange(type = "modified", path = "x.md", movedFrom = null),
                )
            } shouldBe
                ProviderHint.Touched(RelativePath.parse("x.md"))
            tab.observers.observed shouldBe 0
            tab.hub.openPorts shouldBe 0
        }

        test("is not used when observing is off") {
            val tab = BrowserTab()
            val provider = tab.provider(isObserving = false)

            provider.hintWhile {
                tab.observers.observed shouldBe 0
                provider.put(A)
            } shouldBe ProviderHint.Touched(A)
        }
    }
})
