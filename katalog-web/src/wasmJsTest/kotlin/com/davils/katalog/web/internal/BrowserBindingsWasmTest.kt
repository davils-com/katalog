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

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebStorageArea
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NAME: String = "katalog.web:node"

class BrowserBindingsWasmTest : FunSpec({
    context("the bindings of the browser under Node.js") {
        test("find no browser scope") {
            browserScope() shouldBe null
        }

        test("report Web Storage as unavailable instead of throwing") {
            val backend = BrowserStorageBackend(WebStorageArea.Local)

            backend.isAvailable() shouldBe false
            backend.length() shouldBe -1
            backend.read(key = NAME, maxLength = 1) shouldBe StorageRead.Failed(BrowserFailure.Unavailable)
            backend.write(key = NAME, value = NAME) shouldBe BrowserFailure.Unavailable
            backend.subscribe(maxKeyLength = 1) { } shouldBe null
        }

        test("report the file system, locks and channels as unavailable instead of throwing") {
            BrowserOpfsBackend.root() shouldBe BrowserResult.UNAVAILABLE
            BrowserOpfsBackend.estimate() shouldBe BrowserResult.UNAVAILABLE
            BrowserLockBackend.acquire(name = NAME, mode = LockMode.Shared, wait = true) shouldBe
                BrowserResult.UNAVAILABLE
            BrowserBroadcastBackend.open(NAME) shouldBe BrowserResult.UNAVAILABLE
        }

        test("settle a missing promise as unavailable") {
            settled(null) shouldBe BrowserResult.UNAVAILABLE
        }
    }
})
