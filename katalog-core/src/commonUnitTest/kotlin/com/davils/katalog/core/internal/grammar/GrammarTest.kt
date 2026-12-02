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

package com.davils.katalog.core.internal.grammar

import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.GlobProblem
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.PathProblem
import com.davils.katalog.core.path.Scheme
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class GrammarTest : FunSpec({
    context("the roots of file paths") {
        test("tell a drive from what only looks like one") {
            FileRoots.isDrive("C:") shouldBe true
            FileRoots.isDrive("c:") shouldBe false
            FileRoots.isDrive("1:") shouldBe false
            FileRoots.isDrive("C;") shouldBe false
            FileRoots.isDrive("CC:") shouldBe false
            FileRoots.looksLikeRoot("c:") shouldBe true
            FileRoots.looksLikeRoot(null) shouldBe false
            FileRoots.isRoot(null) shouldBe false
        }

        test("tell a share from what only looks like one") {
            FileRoots.isShare("""\\server\share""") shouldBe true
            FileRoots.isShare("""\\server\share\more""") shouldBe false
            FileRoots.isShare("""\\server""") shouldBe false
            FileRoots.isShare("""\\server\sh<are""") shouldBe false
            FileRoots.isShare("server") shouldBe false
            FileRoots.looksLikeRoot("""\\server""") shouldBe true
        }

        test("read a drive only as a whole first name and never climb above it") {
            FileRoots.parse("/C:x").shouldBeInstanceOf<Parsed.Valid<*>>().value shouldBe listOf("C:x")
            FileRoots.parse("/C:/..").shouldBeInstanceOf<Parsed.Invalid<*>>()
        }
    }

    context("schemes") {
        test("are refused when empty or past their length and accept digits and symbols") {
            SchemeGrammar.isValid("") shouldBe false
            SchemeGrammar.isValid("a".repeat(FileSystemLimits.MAX_SCHEME_LENGTH + 1)) shouldBe false
            SchemeGrammar.isValid("a1+b-c.d") shouldBe true
            SchemeGrammar.isValid("a_b") shouldBe false
        }

        test("are named as the problem of a path") {
            Path.problemOf("1x://a") shouldBe PathProblem.InvalidScheme
            Path.problemOf("no-scheme") shouldBe PathProblem.MissingScheme
            Path.problemOf("://a") shouldBe PathProblem.MissingScheme
            Scheme.isValid("memory") shouldBe true
        }
    }

    context("globs") {
        test("refuse escapes that end the pattern") {
            Glob.problemOf("""a\""") shouldBe GlobProblem.DanglingEscape
            Glob.problemOf("""[\""") shouldBe GlobProblem.DanglingEscape
            Glob.problemOf("""[a-\""") shouldBe GlobProblem.DanglingEscape
        }

        test("match a character below, inside and above the ranges of a class") {
            val glob = Glob.parse("[m-ox-z]")
            glob.matchesName("a") shouldBe false
            glob.matchesName("n") shouldBe true
            glob.matchesName("y") shouldBe true
            glob.matchesName("q") shouldBe false
        }
    }
})
