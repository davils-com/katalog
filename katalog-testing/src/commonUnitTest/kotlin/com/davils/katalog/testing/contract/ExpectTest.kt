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

package com.davils.katalog.testing.contract

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.ContractViolation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val WHAT: String = "the value"
private val FOUND: ProviderResult<Int> = ProviderResult.Success(1)
private val MISSING: ProviderResult<Int> = ProviderResult.Failure(FileFailure.NotFound)

class ExpectTest : FunSpec({
    context("an expectation") {
        test("passes what it expects and throws a violation otherwise") {
            Expect.equal(actual = 1, expected = 1, what = WHAT)
            shouldThrow<ContractViolation> { Expect.equal(actual = 1, expected = 2, what = WHAT) }
            shouldThrow<ContractViolation> { Expect.equal(actual = null, expected = 2, what = WHAT) }
            Expect.isTrue(condition = true, what = WHAT)
            shouldThrow<ContractViolation> { Expect.isTrue(condition = false, what = WHAT) }
            Expect.success(FOUND, WHAT) shouldBe 1
            shouldThrow<ContractViolation> { Expect.success(MISSING, WHAT) }
            Expect.failure(MISSING, FileFailure.NotFound, WHAT)
            shouldThrow<ContractViolation> { Expect.failure(FOUND, FileFailure.NotFound, WHAT) }
            shouldThrow<ContractViolation> { Expect.failure(MISSING, FileFailure.Locked, WHAT) }
            Expect.failureOf(MISSING, WHAT) shouldBe FileFailure.NotFound
            shouldThrow<ContractViolation> { Expect.failureOf(FOUND, WHAT) }
        }
    }
})
