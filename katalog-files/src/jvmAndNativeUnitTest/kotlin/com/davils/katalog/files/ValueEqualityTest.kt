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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.attributesOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlin.coroutines.EmptyCoroutineContext

private const val TEXT: String = "text"

private fun storeNamed(name: String): FileStore = FileStore(
    name = name,
    type = TEXT,
    isReadOnly = false,
    totalSpace = 1,
    usableSpace = 1,
    unallocatedSpace = 1,
)

private fun capabilities(isConfined: Boolean): FilesCapabilities = FilesCapabilities(
    backend = FilesBackend.Jdk,
    isConfined = isConfined,
    hasPosixAttributes = true,
    hasDosAttributes = false,
    isNativeWatch = true,
)

class ValueEqualityTest : FunSpec({
    context("a file store") {
        test("equals only a store with the same values") {
            storeNamed(TEXT) shouldBe storeNamed(TEXT)
            storeNamed(TEXT).hashCode() shouldBe storeNamed(TEXT).hashCode()
            storeNamed(TEXT) shouldNotBe storeNamed(TEXT + TEXT)
            storeNamed(TEXT).equals(TEXT) shouldBe false
        }
    }

    context("a file key") {
        test("equals only a key of the same text") {
            FileKey(TEXT) shouldBe FileKey(TEXT)
            FileKey(TEXT).equals(TEXT) shouldBe false
        }
    }

    context("the capabilities") {
        test("equal only capabilities with the same values") {
            capabilities(isConfined = true) shouldBe capabilities(isConfined = true)
            capabilities(isConfined = true).hashCode() shouldBe capabilities(isConfined = true).hashCode()
            capabilities(isConfined = true) shouldNotBe capabilities(isConfined = false)
            capabilities(isConfined = true).equals(TEXT) shouldBe false
        }
    }

    context("a configuration") {
        test("equals only a configuration") {
            val configuration = localFiles(EmptyCoroutineContext).configuration

            configuration shouldBe files().configuration
            configuration.equals(TEXT) shouldBe false
        }
    }

    context("an entry of a walk") {
        test("equals only an entry with the same values") {
            val path = FilePath.parse(TEXT)
            val entry = WalkEntry(path = path, attributes = attributesOf(), depth = 0)

            entry shouldBe WalkEntry(path = path, attributes = attributesOf(), depth = 0)
            entry.hashCode() shouldBe WalkEntry(path = path, attributes = attributesOf(), depth = 0).hashCode()
            entry shouldNotBe WalkEntry(path = path, attributes = attributesOf(), depth = 1)
            entry.equals(TEXT) shouldBe false
            entry.toString() shouldContain "depth=0"
        }
    }
})
