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

package com.davils.katalog.core.internal.watch

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DEPTH: Int = 8
private const val CAPACITY: Int = 3
private val ROOT: Path = Path.parse("memory://")

private fun relative(text: String): RelativePath = RelativePath.parse(text)

class PendingHintsTest : FunSpec({
    context("folding hints") {
        test("turns touches into shallow refreshes and moves into refreshes of both parents") {
            val pending = PendingHints(root = ROOT, maxDepth = DEPTH, maxPending = CAPACITY)
            pending.fold(ProviderHint.Touched(relative("a")))
            pending.fold(ProviderHint.Moved(from = relative("b/c"), to = relative("d/e")))
            val requests = pending.drain()
            requests.map { request -> request.path.toString() } shouldBe listOf(
                "memory://a",
                "memory://b",
                "memory://d",
            )
            requests.all { request -> !request.isRecursive && request.origin == ChangeOrigin.External } shouldBe true
            pending.drain() shouldBe emptyList()
        }

        test("lets a recursive resynchronisation cover what lies below it") {
            val pending = PendingHints(root = ROOT, maxDepth = DEPTH, maxPending = CAPACITY)
            pending.fold(ProviderHint.Touched(relative("a/b")))
            pending.fold(ProviderHint.Resync(relative("a"), isRecursive = true))
            pending.fold(ProviderHint.Touched(relative("a/c")))
            pending.fold(ProviderHint.Resync(relative("x"), isRecursive = false))
            val requests = pending.drain()
            requests.map { request -> request.path.toString() } shouldBe listOf("memory://a", "memory://x")
            requests.first().maxDepth shouldBe DEPTH
            requests.first().origin shouldBe ChangeOrigin.Resynchronization
        }

        test("falls back to one recursive refresh of the root past its capacity") {
            val backlogs = ArrayList<Unit>()
            val pending = PendingHints(root = ROOT, maxDepth = DEPTH, maxPending = CAPACITY) { backlogs.add(Unit) }
            repeat(CAPACITY + 1) { index -> pending.fold(ProviderHint.Touched(relative("f$index"))) }
            pending.drain().single().isRecursive shouldBe true
            backlogs.size shouldBe 1
        }

        test("drops a hint whose path is too long for the root and tells it") {
            val deep = Path.parse("memory://" + List(255) { "a" }.joinToString("/"))
            val dropped = ArrayList<Unit>()
            val pending = PendingHints(
                root = deep,
                maxDepth = DEPTH,
                maxPending = CAPACITY,
                onDropped = { dropped.add(Unit) },
            )
            pending.fold(ProviderHint.Touched(relative("b/c")))
            pending.drain() shouldBe emptyList()
            dropped.size shouldBe 1
        }
    }
})
