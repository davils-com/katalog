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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain

private const val SECRET: String = "hunter2"
private const val KEY: String = "theme"

class WebStorageValuesTest : FunSpec({
    context("a result") {
        test("of success holds its value and never shows it") {
            val success: WebStorageResult<String> = WebStorageResult.Success(SECRET)

            success.valueOrNull() shouldBe SECRET
            success.failureOrNull() shouldBe null
            success shouldBe WebStorageResult.Success(SECRET)
            success.hashCode() shouldBe SECRET.hashCode()
            success shouldNotBe WebStorageResult.Success(KEY)
            success.toString() shouldNotContain SECRET
            success shouldNotBe WebStorageResult.Failure(WebStorageFailure.Refused)
            WebStorageResult.Success(null).hashCode() shouldBe 0
        }

        test("of failure holds its reason") {
            val failure: WebStorageResult<String> = WebStorageResult.Failure(WebStorageFailure.Refused)

            failure.valueOrNull() shouldBe null
            failure.failureOrNull() shouldBe WebStorageFailure.Refused
            failure shouldBe WebStorageResult.Failure(WebStorageFailure.Refused)
            failure.hashCode() shouldBe WebStorageFailure.Refused.hashCode()
            failure shouldNotBe WebStorageResult.Success(KEY)
            failure shouldNotBe WebStorageResult.Failure(WebStorageFailure.Unavailable)
            failure.toString() shouldBe "WebStorageResult.Failure(failure=Refused)"
        }
    }

    context("an event") {
        test("names the key and compares by kind and key") {
            val written = WebStorageEvent.Written(KEY)
            val removed = WebStorageEvent.Removed(KEY)

            written shouldBe WebStorageEvent.Written(KEY)
            removed shouldBe WebStorageEvent.Removed(KEY)
            written.hashCode() shouldBe KEY.hashCode()
            removed.hashCode() shouldBe KEY.hashCode()
            written shouldNotBe removed
            removed shouldNotBe written
            written.toString() shouldBe "WebStorageEvent.Written(key=$KEY)"
            removed.toString() shouldBe "WebStorageEvent.Removed(key=$KEY)"
            WebStorageEvent.Resynchronize.toString() shouldBe "WebStorageEvent.Resynchronize"
        }
    }
})
