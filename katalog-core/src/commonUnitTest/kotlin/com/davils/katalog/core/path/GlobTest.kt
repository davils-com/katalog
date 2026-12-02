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

package com.davils.katalog.core.path

import com.davils.katalog.core.fixture.adversarialText
import com.davils.katalog.core.limit.FileSystemLimits
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.checkAll

private const val MARKDOWN: String = "*.md"
private const val ADVERSARIAL_RUNS: Int = 24

private fun matches(pattern: String, path: String): Boolean = Glob.parse(pattern).matches(RelativePath.parse(path))

private const val DOCS: String = "docs/**"
private const val README_MD: String = "readme.md"

class GlobTest : FunSpec({
    context("wildcards") {
        test("match within one name") {
            matches(pattern = MARKDOWN, path = README_MD) shouldBe true
            matches(pattern = MARKDOWN, path = "docs/readme.md") shouldBe false
            matches(pattern = "read?e.md", path = README_MD) shouldBe true
            matches(pattern = "read?e.md", path = "reade.md") shouldBe false
            matches(pattern = "😀?", path = "😀😁") shouldBe true
        }

        test("match any number of names with a double star") {
            matches(pattern = "**/*.md", path = README_MD) shouldBe true
            matches(pattern = "**/*.md", path = "a/b/c/readme.md") shouldBe true
            matches(pattern = DOCS, path = "docs") shouldBe true
            matches(pattern = DOCS, path = "docs/a/b") shouldBe true
            matches(pattern = "docs/**/x", path = "docs/x") shouldBe true
            matches(pattern = "**/**/x", path = "a/x") shouldBe true
            matches(pattern = DOCS, path = "other/a") shouldBe false
        }

        test("match classes, ranges, negations and escapes") {
            matches(pattern = "[abc].md", path = "b.md") shouldBe true
            matches(pattern = "[a-c].md", path = "d.md") shouldBe false
            matches(pattern = "[!a-c].md", path = "d.md") shouldBe true
            matches(pattern = "[\\]].md", path = "].md") shouldBe true
            matches(pattern = "\\*.md", path = "*.md") shouldBe true
            matches(pattern = "\\*.md", path = "a.md") shouldBe false
            matches(pattern = "a-b,c", path = "a-b,c") shouldBe true
        }

        test("match alternatives of a group") {
            matches(pattern = "*.{md,txt}", path = "a.txt") shouldBe true
            matches(pattern = "*.{md,txt}", path = "a.kt") shouldBe false
            matches(pattern = "{,x}a", path = "a") shouldBe true
            matches(pattern = "{a*b,c}", path = "aXXb") shouldBe true
            matches(pattern = "x{}", path = "x") shouldBe true
        }

        test("match a single name and a path over all layers") {
            Glob.parse(MARKDOWN).matchesName("a.md") shouldBe true
            Glob.parse("**/x.md").matches(Path.parse("data://a.zip!/x.md")) shouldBe true
            Glob.MATCH_ALL.matches(RelativePath.EMPTY) shouldBe true
        }
    }

    context("case sensitivity") {
        test("compares folded names under the sensitivity of the glob") {
            Glob.parse("SECRET/**", CaseSensitivity.Insensitive).matches(RelativePath.parse("secret/key")) shouldBe true
            Glob.parse("secret/**").matches(RelativePath.parse("SECRET/key")) shouldBe false
            val composed = Glob.parse("café", CaseSensitivity.InsensitiveNormalized)
            composed.matchesName("CAFÉ") shouldBe true
            Glob.problemOf("[Z-a]") shouldBe null
            Glob.problemOf("[Z-a]", CaseSensitivity.Insensitive) shouldBe GlobProblem.InvalidRange
        }
    }

    context("parsing") {
        test("names every problem") {
            Glob.problemOf("") shouldBe GlobProblem.Empty
            Glob.problemOf("//") shouldBe GlobProblem.Empty
            Glob.problemOf("a\\") shouldBe GlobProblem.DanglingEscape
            Glob.problemOf("[a") shouldBe GlobProblem.InvalidClass
            Glob.problemOf("[]") shouldBe GlobProblem.InvalidClass
            Glob.problemOf("[!]") shouldBe GlobProblem.InvalidClass
            Glob.problemOf("[a\\") shouldBe GlobProblem.DanglingEscape
            Glob.problemOf("[a-\\") shouldBe GlobProblem.DanglingEscape
            Glob.problemOf("[z-a]") shouldBe GlobProblem.InvalidRange
            Glob.problemOf("{a") shouldBe GlobProblem.UnbalancedGroup
            Glob.problemOf("a}") shouldBe GlobProblem.UnbalancedGroup
            Glob.problemOf("{a{b}}") shouldBe GlobProblem.UnbalancedGroup
            Glob.problemOf("..") shouldBe GlobProblem.InvalidSegment
            Glob.problemOf("a/./b") shouldBe GlobProblem.InvalidSegment
            Glob.parseOrNull("{a") shouldBe null
            shouldThrow<IllegalArgumentException> { Glob.parse("{a") }.message shouldContain "UnbalancedGroup"
        }

        test("accepts the longest pattern and refuses one longer") {
            Glob.problemOf("a".repeat(FileSystemLimits.MAX_GLOB_LENGTH)) shouldBe null
            Glob.problemOf("a".repeat(FileSystemLimits.MAX_GLOB_LENGTH + 1)) shouldBe GlobProblem.TooLong
        }

        test("accepts the most double stars and refuses one more") {
            Glob.problemOf(List(FileSystemLimits.MAX_GLOB_ANY_DEPTH) { "**" }.joinToString("/")) shouldBe null
            Glob.problemOf(
                List(FileSystemLimits.MAX_GLOB_ANY_DEPTH + 1) { "**" }.joinToString("/"),
            ) shouldBe GlobProblem.TooManyAnyDepth
        }

        test("accepts the most segments and refuses one more") {
            Glob.problemOf(List(FileSystemLimits.MAX_DEPTH) { "a" }.joinToString("/")) shouldBe null
            Glob.problemOf(List(FileSystemLimits.MAX_DEPTH + 1) { "?" }.joinToString("/")) shouldBe GlobProblem.TooDeep
        }

        test("tells a literal glob and its literal prefix") {
            Glob.parse("docs/readme.md").isLiteral shouldBe true
            Glob.parse("docs/*.md").isLiteral shouldBe false
            Glob.parse("docs/a/*.md").literalPrefix shouldBe RelativePath.parse("docs/a")
        }

        test("is a value") {
            Glob.parse(MARKDOWN) shouldBe Glob.parse(MARKDOWN)
            (Glob.parse(MARKDOWN) == Glob.parse(MARKDOWN, CaseSensitivity.Insensitive)) shouldBe false
            Glob.parse(MARKDOWN).hashCode() shouldBe Glob.parse(MARKDOWN).hashCode()
            Glob.parse(MARKDOWN).toString() shouldBe "\"*.md\""
            Glob.parse(MARKDOWN).pattern shouldBe MARKDOWN
            Glob.parse(MARKDOWN).sensitivity shouldBe CaseSensitivity.Sensitive
        }
    }

    context("adversarial input") {
        test("never throws anything but a refusal") {
            checkAll(adversarialText, adversarialText) { pattern, name ->
                val glob = Glob.parseOrNull(pattern)
                (glob == null) shouldBe (Glob.problemOf(pattern) != null)
                RelativePath.parseOrNull(name)?.let { path -> glob?.matches(path) }
            }
        }

        test("matches in linear time where a backtracking matcher would not end") {
            val pattern = "*a".repeat(ADVERSARIAL_RUNS) + "b"
            val name = "a".repeat(FileSystemLimits.MAX_NAME_LENGTH)
            Glob.parse(pattern).matchesName(name) shouldBe false
            val deep = List(FileSystemLimits.MAX_GLOB_ANY_DEPTH) { "**" }.joinToString("/") + "/b"
            Glob.parse(deep).matches(RelativePath.of(List(FileSystemLimits.MAX_DEPTH) { "a" })) shouldBe false
        }
    }
})
