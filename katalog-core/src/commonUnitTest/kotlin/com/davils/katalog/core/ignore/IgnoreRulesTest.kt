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

package com.davils.katalog.core.ignore

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.RelativePath
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe

private fun rules(block: IgnoreRulesBuilder.() -> Unit): IgnoreRules {
    val builder = IgnoreRulesBuilder()
    builder.block()
    return builder.build()
}

private fun codesOf(block: IgnoreRulesBuilder.() -> Unit): List<String> {
    val builder = IgnoreRulesBuilder()
    builder.block()
    return builder.validate().violations.map { violation -> violation.code.value }
}

class IgnoreRulesTest : FunSpec({
    context("matching") {
        test("ignores a named entry and everything below it") {
            val ignored = rules { name(".git") }
            ignored.matches(RelativePath.parse("a/.git/config")) shouldBe true
            ignored.matches(RelativePath.parse("a/git")) shouldBe false
            ignored.matches(RelativePath.parse("A/.GIT"), CaseSensitivity.Insensitive) shouldBe true
        }

        test("ignores what a glob matches") {
            val ignored = rules { glob("**/build") }
            ignored.matches(RelativePath.parse("x/build")) shouldBe true
            ignored.matches(RelativePath.parse("x/BUILD"), CaseSensitivity.Insensitive) shouldBe true
            ignored.matches(RelativePath.parse("x/src")) shouldBe false
            rules { glob("[Z-a]") }.matches(RelativePath.parse("Z"), CaseSensitivity.Insensitive) shouldBe true
        }

        test("joins two sets of rules") {
            val joined = rules { name("a") } + rules { glob("b") }
            joined.names shouldBe listOf("a")
            joined.patterns shouldBe listOf("b")
            joined.isEmpty shouldBe false
            IgnoreRules.NONE.isEmpty shouldBe true
            rules { glob("b") }.isEmpty shouldBe false
        }
    }

    context("validating") {
        test("reports invalid names, invalid globs and too many rules") {
            codesOf { name("a/b") } shouldContain FileSystemViolationCodes.INVALID_NAME.value
            codesOf { glob("{") } shouldContain FileSystemViolationCodes.INVALID_GLOB.value
            codesOf {
                repeat(FileSystemLimits.MAX_IGNORE_RULES + 1) { index -> name("n$index") }
            } shouldContain FileSystemViolationCodes.TOO_MANY.value
            codesOf { repeat(FileSystemLimits.MAX_IGNORE_RULES) { index -> name("n$index") } } shouldBe emptyList()
        }

        test("is a value") {
            rules { name("a") } shouldBe rules { name("a", "a") }
            rules { name("a") }.hashCode() shouldBe rules { name("a") }.hashCode()
            rules { glob("x") }.toString() shouldBe "IgnoreRules(names=0, patterns=1)"
        }
    }
})
