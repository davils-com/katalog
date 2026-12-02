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

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebLimits
import com.davils.katalog.web.internal.fixture.FakeLocks
import com.davils.katalog.web.internal.fixture.FakePort
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val LOCK: String = "katalog.web:settings"
private const val RESULT: String = "done"

class LocksAndBroadcastsTest : FunSpec({
    context("a lock") {
        test("runs the block while held and releases it afterwards") {
            val locks = FakeLocks()

            locks.withLock(name = LOCK, mode = LockMode.Exclusive, wait = true) { RESULT } shouldBe
                BrowserResult.Ok(RESULT)
            locks.requests shouldContainExactly listOf("$LOCK/Exclusive/true")
            locks.releases shouldBe 1
        }

        test("is released when the block fails") {
            val locks = FakeLocks()

            shouldThrow<IllegalStateException> {
                locks.withLock(name = LOCK, mode = LockMode.Shared, wait = false) { error("failed") }
            }
            locks.releases shouldBe 1
        }

        test("that is not granted runs nothing") {
            val locks = FakeLocks().apply { failure = BrowserFailure.Busy }
            val runs = mutableListOf<String>()

            locks.withLock(name = LOCK, mode = LockMode.Exclusive, wait = false) { runs += RESULT } shouldBe
                BrowserResult.Failed(BrowserFailure.Busy)
            runs shouldBe emptyList()
            locks.releases shouldBe 0
        }
    }

    context("a broadcast") {
        test("posts a message at the limit and refuses a longer one") {
            val port = FakePort()
            val longest = "m".repeat(WebLimits.MAX_BROADCAST_LENGTH)

            Broadcasts.post(port, longest) shouldBe null
            Broadcasts.post(port, longest + "m") shouldBe BrowserFailure.TooLarge
            port.posted shouldContainExactly listOf(longest)
        }

        test("reports what the channel refuses") {
            val port = FakePort().apply { failure = BrowserFailure.InvalidState }

            Broadcasts.post(port, RESULT) shouldBe BrowserFailure.InvalidState
            port.close()
            port.isClosed shouldBe true
        }
    }
})
