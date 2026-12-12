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

package com.davils.katalog.files.internal.jni

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly

class ListingRecordsTest : FunSpec({
    context("decoding a page of names") {
        test("splits the names at their terminators and leaves out the dot entries") {
            val bytes = ".\u0000..\u0000a.txt\u0000grün\u0000".encodeToByteArray()
            val buffer = DirectBytes.of(bytes)

            ListingRecords.names(buffer, bytes.size) shouldContainExactly listOf("a.txt", "grün")
        }

        test("ignores a name without a terminator") {
            val bytes = "a\u0000partial".encodeToByteArray()

            ListingRecords.names(DirectBytes.of(bytes), bytes.size) shouldContainExactly listOf("a")
        }
    }
})
