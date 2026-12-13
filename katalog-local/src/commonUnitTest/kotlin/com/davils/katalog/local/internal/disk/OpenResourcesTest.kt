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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.local.fixture.Counted
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class OpenResourcesTest : FunSpec({
    context("registering") {
        test("refuses and closes a resource beyond the limit") {
            val resources = OpenResources(limit = 1)
            val first = resources.registered(Counted())
            val second = Counted()

            val refused = shouldThrow<Refused> { resources.registered(second) }

            refused.failure shouldBe FileFailure.Overloaded
            second.closes shouldBe 1
            first.closes shouldBe 0
            resources.remove(first)
            resources.registered(Counted())
            resources.size shouldBe 1
        }

        test("closes every resource once and refuses new ones after closing") {
            val resources = OpenResources(limit = 2)
            val first = resources.registered(Counted())
            val late = Counted()

            resources.closeAll()
            val refused = shouldThrow<Refused> { resources.registered(late) }

            first.closes shouldBe 1
            late.closes shouldBe 1
            refused.failure shouldBe ProviderFailures.closed
            resources.size shouldBe 0
        }
    }
})
