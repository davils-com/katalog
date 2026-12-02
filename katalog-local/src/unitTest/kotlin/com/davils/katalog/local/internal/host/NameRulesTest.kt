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

package com.davils.katalog.local.internal.host

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val DATA: String = "data"

class NameRulesTest : FunSpec({
    context("a single name") {
        test("is valid when the operating system accepts it and it is no staging name") {
            NameRules.isValid(DATA, PathStyle.Posix) shouldBe true
            NameRules.isValid("a:b", PathStyle.Posix) shouldBe true
            NameRules.isValid("a:b", PathStyle.Windows) shouldBe false
            NameRules.isValid("CON", PathStyle.Windows) shouldBe false
            NameRules.isValid("name.", PathStyle.Windows) shouldBe false
            NameRules.isValid("..", PathStyle.Posix) shouldBe false
            NameRules.isValid("a/b", PathStyle.Posix) shouldBe false
            NameRules.isValid(ReservedNames.staging("x"), PathStyle.Posix) shouldBe false
        }
    }

    context("a list of names") {
        test("is refused when one name is invalid or the list is deeper than the limit") {
            NameRules.problemOf(listOf(DATA, "ok"), PathStyle.Posix) shouldBe null
            NameRules.problemOf(listOf(DATA, ""), PathStyle.Posix) shouldBe HostFailure.InvalidName
            NameRules.problemOf(List(LocalLimits.MAX_DEPTH) { DATA }, PathStyle.Posix) shouldBe null
            NameRules.problemOf(
                List(LocalLimits.MAX_DEPTH + 1) { DATA },
                PathStyle.Posix,
            ) shouldBe HostFailure.InvalidName
        }
    }

    context("duplicates by letter case") {
        test("exist only on Windows") {
            val names = listOf("Readme", "README", "other")

            NameRules.foldedDuplicates(names, PathStyle.Posix).shouldBeEmpty()
            NameRules.foldedDuplicates(names, PathStyle.Windows) shouldBe setOf("Readme", "README")
        }

        test("make names equal on Windows only") {
            NameRules.isSame(first = listOf("A"), second = listOf("a"), style = PathStyle.Windows) shouldBe true
            NameRules.isSame(first = listOf("A"), second = listOf("a"), style = PathStyle.Posix) shouldBe false
        }
    }
})
