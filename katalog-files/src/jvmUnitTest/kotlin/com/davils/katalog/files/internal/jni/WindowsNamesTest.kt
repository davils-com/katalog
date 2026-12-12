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
import io.kotest.matchers.shouldBe

private const val DRIVE: String = """C:\data"""
private const val EXTENDED_DRIVE: String = """\\?\C:\data"""
private const val UNC: String = """\\server\share\a"""
private const val EXTENDED_UNC: String = """\\?\UNC\server\share\a"""

class WindowsNamesTest : FunSpec({
    context("extending a Windows path") {
        test("extends a drive path and a UNC path") {
            WindowsNames.extended(DRIVE) shouldBe EXTENDED_DRIVE
            WindowsNames.extended(UNC) shouldBe EXTENDED_UNC
        }

        test("keeps an extended path and any other text") {
            WindowsNames.extended(EXTENDED_DRIVE) shouldBe EXTENDED_DRIVE
            WindowsNames.extended(EXTENDED_UNC) shouldBe EXTENDED_UNC
            WindowsNames.extended("relative") shouldBe "relative"
            WindowsNames.extended("C:") shouldBe "C:"
        }
    }
})
