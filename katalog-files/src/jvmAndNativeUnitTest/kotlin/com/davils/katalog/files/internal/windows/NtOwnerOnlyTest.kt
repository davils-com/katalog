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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SID: String = "S-1-5-21-1-2-3-1001"
private const val TOO_LONG: Int = 200

class NtOwnerOnlyTest : FunSpec({
    context("describing owner-only access") {
        test("grants the user and the system, inherited only by a directory") {
            NtOwnerOnly.of(SID, isDirectory = false) shouldBe "D:P(A;;FA;;;$SID)(A;;FA;;;SY)"
            NtOwnerOnly.of(SID, isDirectory = true) shouldBe "D:P(A;OICI;FA;;;$SID)(A;OICI;FA;;;SY)"
        }

        test("refuses text that is no security identifier") {
            val hostile = listOf(
                "",
                "S-1-",
                "S-1-5--1",
                "S-1-5-)(A;;FA;;;WD",
                "X-1-5",
                "S-1-5-a",
                "S-1-" + "1".repeat(TOO_LONG),
            )

            hostile.forEach { text -> NtOwnerOnly.of(text, isDirectory = true) shouldBe null }
        }
    }
})
