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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain

private const val YAML_FILES: String = "*.yaml"
private const val DEEP_SOURCE: String = "src/**/x.kt"
private const val ONE_CHARACTER: String = "a?.txt"

private fun posix(text: String): FilePath = FilePath.parse(text, PathStyle.Posix)

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

class GlobTest : FunSpec({
    context("wildcards") {
        test("a star matches a run of characters within one name") {
            (posix("config.yaml") matches glob(YAML_FILES)).shouldBeTrue()
            (posix(".yaml") matches glob(YAML_FILES)).shouldBeTrue()
            (posix("app/config.yaml") matches glob(YAML_FILES)).shouldBeFalse()
            (posix("config.yml") matches glob(YAML_FILES)).shouldBeFalse()
            (posix("abc") matches glob("a**c")).shouldBeTrue()
        }

        test("a double star matches any number of names") {
            val yaml = glob("**/*.yaml")

            (posix("/etc/app/config.yaml") matches yaml).shouldBeTrue()
            (posix("config.yaml") matches yaml).shouldBeTrue()
            (posix("a/b/c/d.yaml") matches yaml).shouldBeTrue()
            (posix("a/b/c/d.yml") matches yaml).shouldBeFalse()
            (posix("src/a/b/x.kt") matches glob(DEEP_SOURCE)).shouldBeTrue()
            (posix("src/x.kt") matches glob(DEEP_SOURCE)).shouldBeTrue()
            (posix("lib/x.kt") matches glob(DEEP_SOURCE)).shouldBeFalse()
            (posix("build/a/b") matches glob("build/**")).shouldBeTrue()
        }

        test("a question mark matches exactly one character") {
            (posix("a1.txt") matches glob(ONE_CHARACTER)).shouldBeTrue()
            (posix("a.txt") matches glob(ONE_CHARACTER)).shouldBeFalse()
            (posix("a12.txt") matches glob(ONE_CHARACTER)).shouldBeFalse()
        }

        test("a class matches one character of a set, a range or the complement") {
            (posix("report-7.txt") matches glob("report-[0-9].txt")).shouldBeTrue()
            (posix("report-x.txt") matches glob("report-[0-9].txt")).shouldBeFalse()
            (posix("b") matches glob("[abc]")).shouldBeTrue()
            (posix("d") matches glob("[!abc]")).shouldBeTrue()
            (posix("a") matches glob("[^abc]")).shouldBeFalse()
            (posix("]") matches glob("[]a]")).shouldBeTrue()
            (posix("-") matches glob("[a-]")).shouldBeTrue()
        }

        test("an escape takes the next character literally") {
            (posix("a*b") matches glob("a\\*b")).shouldBeTrue()
            (posix("axb") matches glob("a\\*b")).shouldBeFalse()
            (posix("{x}") matches glob("\\{x\\}")).shouldBeTrue()
        }

        test("braces offer alternatives") {
            val sources = glob("{src,test}/**/*.kt")

            (posix("src/a/B.kt") matches sources).shouldBeTrue()
            (posix("test/B.kt") matches sources).shouldBeTrue()
            (posix("docs/B.kt") matches sources).shouldBeFalse()
            (posix("a.yml") matches glob("a.{yaml,yml}")).shouldBeTrue()
            (posix("a.") matches glob("a.{yaml,}")).shouldBeTrue()
        }

        test("matches the names of a Windows path, ignoring its root") {
            (windows("""C:\data\a.log""") matches glob("data/*.log")).shouldBeTrue()
            (windows("""C:\data\a.log""") matches glob("data/*.txt")).shouldBeFalse()
        }

        test("matches letter case exactly") {
            (posix("A.YAML") matches glob(YAML_FILES)).shouldBeFalse()
        }

        test("stays linear on a pattern that makes a backtracking matcher explode") {
            val name = "a".repeat(n = 200)
            val pattern = "*a".repeat(n = 20) + "b"

            (posix(name) matches glob(pattern)).shouldBeFalse()
            (posix(name + "b") matches glob(pattern)).shouldBeTrue()
        }
    }

    context("errors") {
        test("refuses an empty or a too long pattern without showing it") {
            shouldThrow<IllegalArgumentException> { glob("") }
            val failure = shouldThrow<IllegalArgumentException> { glob("x".repeat(FileLimits.MAX_GLOB_LENGTH + 1)) }
            failure.message.orEmpty() shouldNotContain "xxx"
        }

        test("refuses empty names, open braces and classes and a trailing escape") {
            shouldThrow<IllegalArgumentException> { glob("/etc") }
            shouldThrow<IllegalArgumentException> { glob("a//b") }
            shouldThrow<IllegalArgumentException> { glob("a/") }
            shouldThrow<IllegalArgumentException> { glob("{a,b") }
            shouldThrow<IllegalArgumentException> { glob("{a,{b}}") }
            shouldThrow<IllegalArgumentException> { glob("[abc") }
            shouldThrow<IllegalArgumentException> { glob("[z-a]") }
            shouldThrow<IllegalArgumentException> { glob("abc\\") }
        }

        test("refuses a pattern that expands to too many alternatives") {
            shouldThrow<IllegalArgumentException> { glob("{a,b,c,d}{a,b,c,d}{a,b,c,d}{a,b}") }
        }
    }

    context("values") {
        test("are equal by their pattern and show it escaped") {
            glob("*.kt") shouldBe glob("*.kt")
            glob("*.kt") shouldNotBe glob("*.kts")
            glob("*.kt").hashCode() shouldBe glob("*.kt").hashCode()
            glob("*.kt").pattern shouldBe "*.kt"
            glob("a\u0007").toString() shouldNotContain "\u0007"
            glob("*.kt").equals("*.kt") shouldBe false
        }
    }
})
