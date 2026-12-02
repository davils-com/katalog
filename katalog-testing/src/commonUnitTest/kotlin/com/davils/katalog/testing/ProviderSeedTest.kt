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

import com.davils.katalog.core.memory.memoryProvider
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.io.bytestring.encodeToByteString

private const val STANDARD_FILES: Int = 4
private val LARGE: ProviderSeed = ProviderSeed(files = mapOf("a.md" to "hello".encodeToByteString()))

class ProviderSeedTest : FunSpec({
    context("a seed") {
        test("is a value that shows only its size") {
            val standard = ProviderSeed.STANDARD
            standard.files.size shouldBe STANDARD_FILES
            standard.directories shouldBe setOf("empty")
            standard shouldBe ProviderSeed(standard.files, standard.directories)
            standard.hashCode() shouldBe ProviderSeed(standard.files, standard.directories).hashCode()
            standard shouldNotBe ProviderSeed()
            standard.equals("seed") shouldBe false
            standard.toString() shouldBe "ProviderSeed(files=4, directories=1)"
        }
    }

    context("seeding a provider") {
        test("fails loudly on a directory or a file the provider refuses") {
            shouldThrow<ContractViolation> { memoryProvider { maxNodes = 1 }.seed(ProviderSeed.STANDARD) }
            shouldThrow<ContractViolation> { memoryProvider { maxFileSize = 1L }.seed(LARGE) }
            val provider = memoryProvider()
            provider.seed(LARGE)
            provider.textOf("a.md") shouldBe "hello"
        }
    }
})
