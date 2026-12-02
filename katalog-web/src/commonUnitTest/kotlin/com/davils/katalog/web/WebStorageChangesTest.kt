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

import com.davils.katalog.web.internal.StorageNotice
import com.davils.katalog.web.internal.fixture.FakeStorage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList

private const val PREFIX: String = "inventory."
private const val THEME: String = "theme"
private const val EXPECTED_EVENTS: Int = 3
private const val BEYOND: Int = 10

private fun storageWith(notices: List<StorageNotice>): Pair<WebStorage, FakeStorage> {
    val backend = FakeStorage().apply { this.notices += notices }
    return webStorage {
        prefix = PREFIX
        this.backend = backend
    } to backend
}

class WebStorageChangesTest : FunSpec({
    context("the changes of other tabs") {
        test("report writes, removals and clears of the prefix only") {
            val (storage, backend) = storageWith(
                listOf(
                    StorageNotice(key = "billing.theme", isRemoval = false),
                    StorageNotice(key = "${PREFIX}not valid", isRemoval = false),
                    StorageNotice(key = "$PREFIX$THEME", isRemoval = false),
                    StorageNotice(key = "$PREFIX$THEME", isRemoval = true),
                    StorageNotice(key = null, isRemoval = true),
                ),
            )

            storage.changes.take(EXPECTED_EVENTS).toList() shouldContainExactly listOf(
                WebStorageEvent.Written(THEME),
                WebStorageEvent.Removed(THEME),
                WebStorageEvent.Resynchronize,
            )
            backend.subscriptions shouldBe 1
            backend.closings shouldBe 1
        }

        test("collapse into a resynchronization when the collector falls behind") {
            val notices = (0..<WebLimits.MAX_PENDING_CHANGES + BEYOND).map { index ->
                StorageNotice(key = "${PREFIX}key$index", isRemoval = false)
            }
            val (storage, _) = storageWith(notices)

            val events = storage.changes.take(BEYOND).toList()

            events.first() shouldBe WebStorageEvent.Resynchronize
            events shouldHaveSize BEYOND
        }

        test("complete without an event where there is no Web Storage") {
            val storage = webStorage { prefix = PREFIX }

            storage.changes.toList().shouldBeEmpty()
        }
    }
})
