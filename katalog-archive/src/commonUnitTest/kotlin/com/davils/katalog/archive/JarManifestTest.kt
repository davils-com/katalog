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

package com.davils.katalog.archive

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val MAIN: String = "com.example.Main"
private const val SECTION: String = "com/example/"
private const val SEALED: String = "Sealed"
private const val LIMIT: Int = 3
private const val TEXT_LENGTH: Int = 20
private const val SAMPLE_LENGTH: Int = 2_000
private const val LF: String = "\n"
private const val CR: String = "\r"
private const val CRLF: String = "\r\n"

private val manifest: String = lines(
    "Manifest-Version: 1.0",
    "Main-Class: com.example.Main",
    "Implementation-Title: Example",
    "Implementation-Version: 1.2.3",
    "Implementation-Vendor: Davils",
    "Specification-Version: 1.2",
    "Automatic-Module-Name: com.example",
    "Multi-Release: TRUE",
    "Class-Path: lib/a.jar  lib/b.jar",
    "X-Long-Value: first",
    " second",
    "",
    "Name: com/example/",
    "Sealed: true",
    "",
    "Name: com/example/",
    "sealed: false",
    "Extra: yes",
    "",
    "Name: other/",
)

private fun lines(vararg lines: String): String = lines.joinToString(separator = LF)

private fun limits(block: ZipLimitsBuilder.() -> Unit): ZipLimits = zipLimits(block)

class JarManifestTest : FunSpec({
    context("the main section") {
        test("offers the common attributes") {
            val parsed = JarManifest.parse(manifest)

            parsed.mainClass shouldBe MAIN
            parsed.implementationTitle shouldBe "Example"
            parsed.implementationVersion shouldBe "1.2.3"
            parsed.implementationVendor shouldBe "Davils"
            parsed.specificationVersion shouldBe "1.2"
            parsed.automaticModuleName shouldBe "com.example"
            parsed.isMultiRelease shouldBe true
            parsed.classPath shouldContainExactly listOf("lib/a.jar", "lib/b.jar")
        }

        test("finds attributes without regard to letter case and joins continued lines") {
            val parsed = JarManifest.parse(manifest)

            parsed["main-class"] shouldBe MAIN
            parsed["X-LONG-VALUE"] shouldBe "firstsecond"
            parsed["Missing"] shouldBe null
        }

        test("lets a later value win under the first spelling") {
            val parsed = JarManifest.parse(lines("Main-Class: first", "main-class: second", ""))

            parsed.mainAttributes shouldBe mapOf("Main-Class" to "second")
        }

        test("reads lines that end with CR LF or CR") {
            val parsed = JarManifest.parse("Main-Class: a" + CRLF + "X: b" + CR + "Y: c")

            parsed.mainAttributes.keys shouldContainExactlyInAnyOrder
                listOf("Main-Class", "X", "Y")
        }

        test("ignores lines without a valid attribute name") {
            val parsed = JarManifest.parse(
                lines(": empty", "no separator", "bad name: x", "\u00C4: z", "ok_name-1: y", " ortho") + CR,
            )

            parsed.mainAttributes shouldBe mapOf("ok_name-1" to "yortho")
        }

        test("leaves out the optional attributes when they are missing") {
            val parsed = JarManifest.parse("")

            parsed.mainClass shouldBe null
            parsed.isMultiRelease shouldBe false
            parsed.classPath.shouldBeEmpty()
            parsed.sections shouldBe emptyMap()
        }

        test("ignores a continuation line that has nothing to continue") {
            JarManifest.parse(" Main-Class: x").mainAttributes shouldBe emptyMap()
        }
    }

    context("named sections") {
        test("are merged by name, without the name attribute and without nameless sections") {
            val parsed = JarManifest.parse(manifest + lines("", "", "No-Name: here", ""))

            parsed.sections.keys shouldContainExactlyInAnyOrder listOf(SECTION, "other/")
            parsed.sections.getValue(SECTION) shouldBe mapOf(SEALED to "false", "Extra" to "yes")
            parsed.attribute(section = SECTION, name = "SEALED") shouldBe "false"
            parsed.attribute(section = "missing/", name = SEALED) shouldBe null
        }
    }

    context("value semantics") {
        test("compare by attributes and never show values") {
            val parsed = JarManifest.parse(manifest)

            parsed shouldBe JarManifest.parse(manifest)
            parsed.hashCode() shouldBe JarManifest.parse(manifest).hashCode()
            parsed shouldNotBe JarManifest.parse("")
            parsed.equals(MAIN) shouldBe false
            parsed.toString() shouldNotContain MAIN
        }
    }

    context("the limits") {
        test("may be reached") {
            val bounded = limits {
                maxManifestLength = TEXT_LENGTH
                maxManifestSections = 2
                maxManifestAttributes = 1
            }

            JarManifest.parse(lines("A: 1", "", "Name: b", ""), bounded).sections.size shouldBe 1
        }

        test("refuse a text, a section or an attribute past them") {
            shouldThrow<IllegalArgumentException> {
                JarManifest.parse("A".repeat(LIMIT + 1), limits { maxManifestLength = LIMIT })
            }
            shouldThrow<IllegalArgumentException> {
                JarManifest.parse(lines("A: 1", "", "B: 2", "", "C: 3"), limits { maxManifestSections = 2 })
            }
            shouldThrow<IllegalArgumentException> {
                JarManifest.parse(lines("A: 1", "B: 2"), limits { maxManifestAttributes = 1 })
            }
        }

        test("hold for any text") {
            checkAll(Arb.string(0..SAMPLE_LENGTH)) { text ->
                val result = runCatching { JarManifest.parse(text) }

                result.exceptionOrNull() shouldBe null
            }
        }
    }
})
