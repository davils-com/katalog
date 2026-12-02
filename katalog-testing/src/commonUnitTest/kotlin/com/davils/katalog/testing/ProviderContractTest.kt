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

package com.davils.katalog.testing

import com.davils.katalog.core.provider.ProviderCapability
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val EVERYTHING: Set<ProviderCapability> = ProviderCapability.entries.toSet()
private const val SINGLE_BYTE: Int = 1
private const val EIGHT: Int = 8

class ProviderContractTest : FunSpec({
    coroutineTestScope = true

    context("the provider in memory") {
        test("passes every check of the contract in chunks of the default size") {
            val contract = ProviderContract(MemoryProviderFixture, EVERYTHING)
            contract.checks().forEach { check -> check.run() }
        }

        test("passes every check of the contract in chunks of a single byte") {
            val contract = ProviderContract(MemoryProviderFixture, EVERYTHING, chunkSize = SINGLE_BYTE)
            contract.checks().forEach { check -> check.run() }
        }
    }

    context("a contract") {
        test("refuses a chunk size that is not positive") {
            shouldThrow<IllegalArgumentException> { ProviderContract(MemoryProviderFixture, EVERYTHING, chunkSize = 0) }
        }

        test("holds only the checks of the declared capabilities") {
            val checks = ProviderContract(MemoryProviderFixture, emptySet()).checks()
            val groups = checks.map { check -> check.group }
            groups.toSet() shouldBe setOf("declaration", "attributes", "listing", "reading")
            val everything = ProviderContract(MemoryProviderFixture, EVERYTHING).checks()
            checks.first() shouldBe everything.first()
            checks.first().hashCode() shouldBe checks.first().hashCode()
            checks.first().equals(checks.first().name) shouldBe false
            checks.first().toString() shouldBe "declaration: implements exactly the declared capabilities"
            MemoryProviderFixture.toString() shouldBe "MemoryProviderFixture"
            ProviderContract.DEFAULT_CHUNK_SIZE shouldBe EIGHT
        }
    }
})
