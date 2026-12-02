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

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderCapability
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.testing.fixture.GreedyProvider
import com.davils.katalog.testing.fixture.HintingProvider
import com.davils.katalog.testing.fixture.ReadOnlyProvider
import com.davils.katalog.testing.fixture.inGroup
import com.davils.katalog.testing.fixture.named
import com.davils.katalog.testing.fixture.seeded
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec

private val WRITING: Set<ProviderCapability> = setOf(ProviderCapability.Write)
private val WATCHING: Set<ProviderCapability> = setOf(ProviderCapability.Write, ProviderCapability.Watch)
private val ELSEWHERE: RelativePath = RelativePath.parse("elsewhere/x")

private fun hinting(hintOf: (RelativePath) -> ProviderHint): ProviderFixture =
    seeded { memory -> HintingProvider(memory, hintOf) }

class ContractViolationTest : FunSpec({
    coroutineTestScope = true

    context("a provider that declares more than it implements") {
        test("violates the declaration and every check of the missing capability") {
            val checks = ProviderContract(seeded { memory -> ReadOnlyProvider(memory) }, WRITING).checks()
            shouldThrow<ContractViolation> { checks.named("implements exactly the declared capabilities").run() }
            val writing = checks.inGroup("writing")
            shouldThrow<ContractViolation> { writing.first().run() }
        }
    }

    context("a provider that collects an endless write") {
        test("violates the limits of a write") {
            val checks = ProviderContract(seeded { memory -> GreedyProvider(memory) }, WRITING).checks()
            val endless = checks.named("stops collecting an endless write at the largest size")
            shouldThrow<ContractViolation> { endless.run() }
            val past = checks.named("refuses a write one byte past the largest size and keeps the file")
            shouldThrow<ContractViolation> { past.run() }
        }
    }

    context("a watched provider") {
        test("passes with a hint at the path, at a root above it or at a move of it") {
            val shapes: List<(RelativePath) -> ProviderHint> = listOf(
                { path -> ProviderHint.Touched(path) },
                { _ -> ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true) },
                { path -> ProviderHint.Moved(from = path, to = ELSEWHERE) },
                { path -> ProviderHint.Moved(from = ELSEWHERE, to = path) },
            )
            shapes.forEach { shape ->
                val checks = ProviderContract(hinting(shape), WATCHING).checks()
                checks.inGroup("watching").forEach { check -> check.run() }
            }
        }

        test("violates the contract with a hint elsewhere or without writing") {
            val elsewhere = ProviderContract(hinting { _ -> ProviderHint.Touched(ELSEWHERE) }, WATCHING).checks()
            shouldThrow<ContractViolation> { elsewhere.named("hints at a deletion").run() }
            val readOnly = seeded { memory -> FakeWatchProvider(ReadOnlyProvider(memory)) }
            val checks = ProviderContract(readOnly, setOf(ProviderCapability.Watch)).checks()
            shouldThrow<ContractViolation> { checks.named("hints at a write it performed itself").run() }
        }
    }
})
