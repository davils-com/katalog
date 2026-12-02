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

import com.davils.katalog.web.WebStorageArea
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NAME: String = "katalog.web:test"

class BrowserBindingsTest : FunSpec({
    context("on the hosts of the tests, the JVM and Node.js") {
        test("Web Storage is unavailable in both areas") {
            WebStorageArea.entries.forEach { area ->
                val backend = storageBackendOf(area)

                backend.isAvailable() shouldBe false
                backend.length() shouldBe -1
                backend.keyAt(index = 0, maxLength = 1) shouldBe null
                backend.read(key = NAME, maxLength = 1) shouldBe StorageRead.Failed(BrowserFailure.Unavailable)
                backend.write(key = NAME, value = NAME) shouldBe BrowserFailure.Unavailable
                backend.remove(NAME) shouldBe BrowserFailure.Unavailable
                backend.subscribe(maxKeyLength = 1) { } shouldBe null
            }
        }

        test("the origin private file system and the storage manager are unavailable") {
            val backend = opfsBackend()

            backend.root() shouldBe BrowserResult.UNAVAILABLE
            backend.estimate() shouldBe BrowserResult.UNAVAILABLE
            backend.persist() shouldBe BrowserResult.UNAVAILABLE
            backend.isPersisted() shouldBe BrowserResult.UNAVAILABLE
        }

        test("locks and channels are unavailable") {
            lockBackend().acquire(name = NAME, mode = LockMode.Exclusive, wait = false) shouldBe
                BrowserResult.UNAVAILABLE
            broadcastBackend().open(NAME) shouldBe BrowserResult.UNAVAILABLE
        }

        test("no feature of the browser is present") {
            browserFeatures() shouldBe BrowserFeatures.NONE
        }
    }
})
