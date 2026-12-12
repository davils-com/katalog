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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.directory
import com.davils.katalog.files.file
import com.davils.katalog.files.files
import com.davils.katalog.files.getOrThrow
import com.davils.katalog.files.scratch
import com.davils.katalog.files.walk
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly

private val withoutKeys: Alteration = Alteration(
    attributes = { _, found -> found.map { attributes -> attributes.altered(key = null) } },
)

class WalkerTest : FunSpec({
    val files = files()

    context("walking a tree") {
        test("descends into directories without keys") {
            files.scratch { directory ->
                val sub = directory(directory.resolve("sub"))
                file(sub.resolve("a.txt"))

                val disk = altered(withoutKeys)
                val entries = disk.walk(directory).getOrThrow()

                entries.map { entry -> entry.depth } shouldContainExactly listOf(0, 1, 2)
            }
        }

        test("refuses a depth outside the configured range") {
            files.scratch { directory ->
                shouldThrow<IllegalArgumentException> { walk(directory, maxDepth = -1) }
                shouldThrow<IllegalArgumentException> { walk(directory, maxDepth = configuration.maxWalkDepth + 1) }
            }
        }
    }
})
