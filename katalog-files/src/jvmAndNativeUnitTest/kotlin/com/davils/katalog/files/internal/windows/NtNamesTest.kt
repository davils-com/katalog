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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val FILE: String = "a.txt"

class NtNamesTest : FunSpec({
    context("checking names") {
        test("hands a single name on and the dot as the handle itself") {
            NtNames.entry(FILE).ok() shouldBe FILE
            NtNames.entry(".").ok() shouldBe ""
        }

        test("refuses the dot where it would change the handle itself") {
            NtNames.created(".") shouldFailWith FileError.AlreadyExists
            NtNames.changed(".") shouldFailWith FileError.InvalidPath
        }

        test("refuses the parent, separators, streams, control characters and empty names") {
            val hostile = listOf("..", "a\\b", "a/b", "a:stream", "a\u0000", "\u001F", "", "NUL")

            hostile.forEach { name -> NtNames.entry(name) shouldFailWith FileError.InvalidPath }
        }
    }
})
