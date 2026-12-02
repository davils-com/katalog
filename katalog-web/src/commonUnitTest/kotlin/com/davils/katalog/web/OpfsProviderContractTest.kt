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

import com.davils.katalog.core.provider.ProviderCapability
import com.davils.katalog.testing.ProviderContract
import com.davils.katalog.web.internal.fixture.OpfsFixture
import io.kotest.core.spec.style.FunSpec

private val capabilities: Set<ProviderCapability> = setOf(
    ProviderCapability.Write,
    ProviderCapability.Move,
    ProviderCapability.Watch,
    ProviderCapability.Lock,
    ProviderCapability.Append,
)

class OpfsProviderContractTest : FunSpec({
    mapOf("with the move of the browser" to true, "with a copy and a deletion" to false).forEach { (label, isNative) ->
        context("the provider contract $label") {
            val contract = ProviderContract(OpfsFixture(isMoveSupported = isNative), capabilities)
            contract.checks().forEach { check ->
                test(check.toString()) { check.run() }
            }
        }
    }
})
