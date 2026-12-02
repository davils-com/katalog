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

package com.davils.katalog.core.internal.refresh

import com.davils.katalog.core.event.ChangeOrigin
import com.davils.katalog.core.path.Path
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DEPTH: Int = 4

private fun request(
    text: String,
    isRecursive: Boolean,
    maxDepth: Int = 0,
    origin: ChangeOrigin = ChangeOrigin.External,
) = RefreshRequest(path = Path.parse("memory://$text"), isRecursive = isRecursive, maxDepth = maxDepth, origin = origin)

class RefreshQueueTest : FunSpec({
    context("covering") {
        test("covers what lies within its depth and itself when shallow") {
            val root = request("", isRecursive = true, maxDepth = DEPTH)
            root.covers(request("a/b", isRecursive = false)) shouldBe true
            root.covers(request("a/b", isRecursive = true, maxDepth = DEPTH)) shouldBe false
            request("a", isRecursive = false).covers(request("a", isRecursive = false)) shouldBe true
            request("a", isRecursive = false).covers(request("a/b", isRecursive = false)) shouldBe false
            val layered = RefreshRequest(
                path = Path.parse("memory://x!/y"),
                isRecursive = false,
                maxDepth = 0,
                origin = ChangeOrigin.External,
            )
            root.covers(layered) shouldBe false
            request("a", isRecursive = true, maxDepth = DEPTH).covers(request("b", isRecursive = false)) shouldBe false
        }

        test("absorbs another request into one") {
            val deep = request(
                text = "a",
                isRecursive = true,
                maxDepth = DEPTH,
                origin = ChangeOrigin.Resynchronization,
            )
            val merged = request("a", isRecursive = false).absorb(deep)
            merged.isRecursive shouldBe true
            merged.maxDepth shouldBe DEPTH
            merged.origin shouldBe ChangeOrigin.Resynchronization
        }
    }

    context("merging") {
        test("keeps one request per covered path") {
            val queue = RefreshQueue()
            queue.merge(request("a/b", isRecursive = false))
            queue.merge(request("a/b", isRecursive = false))
            queue.merge(request("", isRecursive = true, maxDepth = DEPTH))
            queue.merge(request("c", isRecursive = false))
            queue.merge(request("d", isRecursive = true, maxDepth = DEPTH + DEPTH))
            queue.merge(request("d", isRecursive = false))
            val taken = queue.takeAll()
            taken.map { pending -> pending.path.toString() } shouldBe listOf("memory://", "memory://d")
            queue.takeAll() shouldBe emptyList()
        }

        test("completes and cancels every merged caller") {
            val first = request("a", isRecursive = false)
            val second = request("a", isRecursive = false)
            val merged = first.absorb(second)
            merged.cancel()
            first.completion.isCancelled shouldBe true
            second.completion.isCancelled shouldBe true
        }
    }
})
