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

import com.davils.katalog.web.WebStorageFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val QUOTA: String = "QuotaExceededError"

class BrowserErrorsTest : FunSpec({
    context("the names of DOM exceptions") {
        test("map to typed failures") {
            mapOf(
                "NotFoundError" to BrowserFailure.NotFound,
                "TypeMismatchError" to BrowserFailure.TypeMismatch,
                "TypeError" to BrowserFailure.InvalidName,
                QUOTA to BrowserFailure.QuotaExceeded,
                "NS_ERROR_DOM_QUOTA_REACHED" to BrowserFailure.QuotaExceeded,
                "NoModificationAllowedError" to BrowserFailure.NoModificationAllowed,
                "InvalidModificationError" to BrowserFailure.InvalidModification,
                "InvalidStateError" to BrowserFailure.InvalidState,
                "NotAllowedError" to BrowserFailure.NotAllowed,
                "SecurityError" to BrowserFailure.Security,
                "AbortError" to BrowserFailure.Aborted,
                "NotSupportedError" to BrowserFailure.Unavailable,
                UNAVAILABLE_NAME to BrowserFailure.Unavailable,
                BUSY_NAME to BrowserFailure.Busy,
            ).forEach { (name, failure) -> browserFailureOf(name) shouldBe failure }
        }

        test("map an unknown or missing name to a plain failure") {
            browserFailureOf(null) shouldBe BrowserFailure.Failed
            browserFailureOf("") shouldBe BrowserFailure.Failed
            browserFailureOf("notfounderror") shouldBe BrowserFailure.Failed
        }

        test("never fail on any text") {
            checkAll(Arb.string()) { name -> browserFailureOf(name) }
        }
    }

    context("the failures of Web Storage") {
        test("keep the quota and the absence apart and refuse everything else") {
            storageFailureOf(BrowserFailure.QuotaExceeded) shouldBe WebStorageFailure.QuotaExceeded
            storageFailureOf(BrowserFailure.Unavailable) shouldBe WebStorageFailure.Unavailable
            storageFailureOf(BrowserFailure.Security) shouldBe WebStorageFailure.Refused
            storageFailureOf(BrowserFailure.Failed) shouldBe WebStorageFailure.Refused
        }
    }
})
