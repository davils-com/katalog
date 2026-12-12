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
import io.kotest.matchers.shouldBe

private const val CONFIG: String = "/etc/app/config.yaml"
private const val PROFILE: String = ".profile"

private fun posix(text: String): FilePath = FilePath.parse(text, PathStyle.Posix)

class PathHelpersTest : FunSpec({
    context("names") {
        test("split the last name into stem and extension") {
            val config = posix(CONFIG)

            config.stem shouldBe "config"
            config.extension shouldBe "yaml"
            posix("archive.tar.gz").stem shouldBe "archive.tar"
            posix("archive.tar.gz").extension shouldBe "gz"
            posix(PROFILE).stem shouldBe PROFILE
            posix(PROFILE).extension shouldBe ""
            posix("README").extension shouldBe ""
            posix("name.").stem shouldBe "name"
            posix("name.").extension shouldBe ""
            posix("/").stem shouldBe ""
            posix("..").stem shouldBe ".."
        }

        test("replace the extension") {
            posix(CONFIG).withExtension("bak") shouldBe posix("/etc/app/config.bak")
            posix("README").withExtension("md") shouldBe posix("README.md")
            posix("a.txt").withExtension("") shouldBe posix("a")
            shouldThrow<IllegalArgumentException> { posix("/").withExtension("txt") }
            shouldThrow<IllegalArgumentException> { posix("a.txt").withExtension("x/y") }
        }
    }

    context("building") {
        test("joins with the division operator") {
            posix("/srv") / "data" / "2026" shouldBe posix("/srv/data/2026")
            posix("/srv") / posix("data/x") shouldBe posix("/srv/data/x")
        }

        test("joins parts and parses text in the style of the running program") {
            val style = PathStyle.current
            val separator = style.separator

            path("srv", "data", "2026") shouldBe FilePath.parse("srv${separator}data${separator}2026", style)
            path("a") shouldBe FilePath.parse("a", style)
            "C:\\data".toFilePath(PathStyle.Windows) shouldBe FilePath.parse("C:\\data", PathStyle.Windows)
            "a/b".toFilePath() shouldBe FilePath.parse("a/b")
        }

        test("leads from a base to a path") {
            posix(CONFIG).relativeTo(posix("/etc")) shouldBe posix("app/config.yaml")
        }
    }
})
