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

package com.davils.katalog.files.internal.path

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val LETTER: Char = 'C'

class PathAlgebraTest : FunSpec({
    context("naming the drive of a root") {
        test("names the letter of a drive") {
            PathAlgebra.driveOf(PathRoot.Drive(LETTER)) shouldBe LETTER
            PathAlgebra.driveOf(PathRoot.DriveRelative(LETTER)) shouldBe LETTER
        }

        test("names no drive for every other root") {
            val roots = listOf(
                null,
                PathRoot.Slash,
                PathRoot.Backslash,
                PathRoot.Share(server = "host", share = "data"),
            )

            roots.map { root -> PathAlgebra.driveOf(root) } shouldBe listOf(null, null, null, null)
        }
    }
})
