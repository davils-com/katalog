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
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.property.checkAll

private const val DOCS: String = "docs/readme.md"
private const val README: String = "readme.md"

class RelativePathTest : FunSpec({
    context("parsing") {
        test("normalises separators, dots and climbs") {
            RelativePath.parse("/docs//./a/../readme.md").toString() shouldBe DOCS
            RelativePath.parse("").isEmpty shouldBe true
        }

        test("refuses a climb above the root") {
            RelativePath.problemOf("..") shouldBe PathProblem.EscapesRoot
            RelativePath.parseOrNull("a/../..") shouldBe null
            shouldThrow<IllegalArgumentException> { RelativePath.parse("../x") }
        }

        test("refuses control characters, unpaired surrogates and a trailing marker of a layer") {
            RelativePath.problemOf("a\u0000b") shouldBe PathProblem.InvalidCharacter
            RelativePath.problemOf("a\u007fb") shouldBe PathProblem.InvalidCharacter
            RelativePath.problemOf("a\u0085b") shouldBe PathProblem.InvalidCharacter
            RelativePath.problemOf("a\uD800") shouldBe PathProblem.InvalidCharacter
            RelativePath.problemOf("\uDC00a") shouldBe PathProblem.InvalidCharacter
            RelativePath.problemOf("bang!") shouldBe PathProblem.LayerMarker
            RelativePath.problemOf("a!b/\uD83D\uDE00") shouldBe null
        }

        test("accepts a name of the longest length and refuses one longer") {
            RelativePath.problemOf("a".repeat(FileSystemLimits.MAX_NAME_LENGTH)) shouldBe null
            RelativePath.problemOf("a".repeat(FileSystemLimits.MAX_NAME_LENGTH + 1)) shouldBe PathProblem.NameTooLong
        }

        test("accepts the most names and refuses one more") {
            RelativePath.problemOf(List(FileSystemLimits.MAX_DEPTH) { "a" }.joinToString("/")) shouldBe null
            RelativePath.problemOf(
                List(FileSystemLimits.MAX_DEPTH + 1) { "a" }.joinToString("/"),
            ) shouldBe PathProblem.TooDeep
        }

        test("accepts the longest text and refuses one longer") {
            val longest = "a/".repeat(FileSystemLimits.MAX_PATH_LENGTH / 2) + "a"
            RelativePath.problemOf(longest.take(FileSystemLimits.MAX_PATH_LENGTH)) shouldNotBe PathProblem.TooLong
            RelativePath.problemOf("a".repeat(FileSystemLimits.MAX_PATH_LENGTH + 1)) shouldBe PathProblem.TooLong
        }

        test("never throws anything but a refusal and reads back what it writes") {
            checkAll(adversarialText) { text ->
                val parsed = RelativePath.parseOrNull(text)
                parsed?.let { path -> RelativePath.parse(path.toString()) shouldBe path }
                parsed?.run { segments.forEach { name -> name shouldNotContain "/" } }
                (parsed == null) shouldBe (RelativePath.problemOf(text) != null)
            }
        }
    }

    context("creating from names") {
        test("takes single names") {
            RelativePath.of("docs", README).toString() shouldBe DOCS
            RelativePath.of(listOf("docs")).name shouldBe "docs"
        }

        test("refuses a name that is no single name") {
            shouldThrow<IllegalArgumentException> { RelativePath.of("a/b") }
            shouldThrow<IllegalArgumentException> { RelativePath.of(".") }
            shouldThrow<IllegalArgumentException> { RelativePath.of(List(FileSystemLimits.MAX_DEPTH + 1) { "a" }) }
        }
    }

    context("navigating") {
        test("knows its parent, name and depth") {
            val path = RelativePath.parse(DOCS)
            path.depth shouldBe 2
            path.name shouldBe README
            path.parent shouldBe RelativePath.parse("docs")
            RelativePath.EMPTY.parent shouldBe null
            RelativePath.EMPTY.parentOrRoot shouldBe RelativePath.EMPTY
            RelativePath.EMPTY.name shouldBe null
        }

        test("resolves texts, paths and children") {
            val docs = RelativePath.parse("docs")
            docs.resolve("../other").toString() shouldBe "other"
            docs.resolveOrNull("../..") shouldBe null
            docs.resolve(RelativePath.parse(README)).toString() shouldBe DOCS
            docs.child(README).toString() shouldBe DOCS
            shouldThrow<IllegalArgumentException> { docs.child("a/b") }
            shouldThrow<IllegalArgumentException> { docs.resolve("../../x") }
            val deep = RelativePath.of(List(FileSystemLimits.MAX_DEPTH) { "a" })
            shouldThrow<IllegalArgumentException> { deep.resolve(docs) }
        }

        test("relates paths") {
            val path = RelativePath.parse(DOCS)
            path.startsWith(RelativePath.parse("docs")) shouldBe true
            path.startsWith(RelativePath.parse("doc")) shouldBe false
            RelativePath.parse("docs").startsWith(path) shouldBe false
            path.relativeTo(RelativePath.parse("docs")) shouldBe RelativePath.parse(README)
            path.relativeTo(RelativePath.parse("other")) shouldBe null
            path.drop(1).toString() shouldBe README
            val dropped = RelativePath.EMPTY.drop(1)
            dropped.segments.shouldBeEmpty()
        }

        test("orders paths name by name") {
            (RelativePath.parse("a/b") < RelativePath.parse("a/c")) shouldBe true
            (RelativePath.parse("a") < RelativePath.parse("a/b")) shouldBe true
            RelativePath.parse("a").compareTo(RelativePath.parse("a")) shouldBe 0
            RelativePath.parse("a").hashCode() shouldBe RelativePath.of("a").hashCode()
            RelativePath.parse("a").equals("a") shouldBe false
        }
    }
})
