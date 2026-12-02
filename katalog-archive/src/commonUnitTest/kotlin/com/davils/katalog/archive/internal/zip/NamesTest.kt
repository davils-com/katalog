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

package com.davils.katalog.archive.internal.zip

import com.davils.katalog.archive.SkippedEntry
import com.davils.katalog.archive.UnsafeEntryReason
import com.davils.katalog.archive.fixture.names
import com.davils.katalog.archive.fixture.open
import com.davils.katalog.archive.fixture.zip
import com.davils.katalog.archive.internal.UnsupportedFeature
import com.davils.katalog.testing.archive.ZipEntryBuilder
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.io.bytestring.ByteString

private const val CONTENT: String = "content"
private const val HOST_LIMIT: Int = 255
private const val SAFE_NAMES: Int = 5
private const val REVERSED: String = "a\u202Eb"
private const val SAFE: String = "safe.txt"
private const val COMPOSED: String = "caf\u00E9.txt"
private const val DECOMPOSED: String = "cafe\u0301.txt"
private const val CP437_E_ACUTE: Byte = 0x82.toByte()
private const val INVALID_UTF8: Byte = 0xC3.toByte()

private suspend fun skippedOf(vararg names: String): List<SkippedEntry> = open(
    zip {
        names.forEach { name ->
            entry(name) {
                text = CONTENT
                utf8()
            }
        }
    },
).index.skipped

private suspend fun reasonOf(name: String): UnsafeEntryReason? = skippedOf(name).singleOrNull()?.reason

class NamesTest : FunSpec({
    context("an unsafe name is skipped with its reason") {
        listOf(
            "/etc/passwd" to UnsafeEntryReason.AbsolutePath,
            "C:/windows" to UnsafeEntryReason.AbsolutePath,
            "a:b" to UnsafeEntryReason.AbsolutePath,
            "a\\b" to UnsafeEntryReason.Backslash,
            "a\u0000b" to UnsafeEntryReason.ControlCharacter,
            "a\u007Fb" to UnsafeEntryReason.ControlCharacter,
            "a\u0085b" to UnsafeEntryReason.ControlCharacter,
            "a\u202Etxt.exe" to UnsafeEntryReason.InvisibleCharacter,
            "a\u200Bb" to UnsafeEntryReason.InvisibleCharacter,
            "\uFEFFbom" to UnsafeEntryReason.InvisibleCharacter,
            "../evil" to UnsafeEntryReason.ParentReference,
            "a/../../evil" to UnsafeEntryReason.ParentReference,
            "./a" to UnsafeEntryReason.CurrentReference,
            "a//b" to UnsafeEntryReason.EmptySegment,
            "" to UnsafeEntryReason.EmptySegment,
            "outer.jar!/inner" to UnsafeEntryReason.LayerSeparator,
            "!" to UnsafeEntryReason.LayerSeparator,
            "dir/.katalog-staging.0123456789abcdef.part" to UnsafeEntryReason.ReservedName,
            "CON" to UnsafeEntryReason.WindowsDeviceName,
            "dir/nul.txt" to UnsafeEntryReason.WindowsDeviceName,
            "dir/a:b" to UnsafeEntryReason.WindowsCharacter,
            "what?" to UnsafeEntryReason.WindowsCharacter,
            "trailing." to UnsafeEntryReason.TrailingDotOrSpace,
            "trailing " to UnsafeEntryReason.TrailingDotOrSpace,
            "a".repeat(HOST_LIMIT + 1) to UnsafeEntryReason.SegmentTooLong,
        ).forEachIndexed { index, (name, reason) ->
            test("as $reason, case $index") {
                reasonOf(name) shouldBe reason
            }
        }
    }

    context("names that are safe") {
        test("are kept, directories with their slash") {
            val archive = open(
                zip {
                    file(name = "a/b/c.txt", text = CONTENT)
                    entry("a/")
                    file(name = "noext", text = CONTENT)
                    file(name = "unicode-\u00FC\u4E2D.txt", text = CONTENT)
                    file(name = "a".repeat(HOST_LIMIT), text = CONTENT)
                },
            )

            archive.index.skipped.shouldBeEmpty()
            archive.names().size shouldBe SAFE_NAMES
        }
    }

    context("collisions") {
        test("skip a second entry of the same name and keep the first") {
            val skipped = skippedOf(SAFE, SAFE)

            skipped.map(SkippedEntry::position) shouldContainExactly listOf(1)
            skipped.single().reason shouldBe UnsafeEntryReason.Duplicate
        }

        test("skip names equal under normalization or letter case") {
            reasonOf(COMPOSED).shouldBeNullAnd()
            skippedOf(COMPOSED, DECOMPOSED).single().reason shouldBe UnsafeEntryReason.NormalizationDuplicate
            skippedOf("Readme", "README").single().reason shouldBe UnsafeEntryReason.CaseDuplicate
            skippedOf("dir/a", "DIR/b").single().reason shouldBe UnsafeEntryReason.CaseDuplicate
            skippedOf("stra\u00DFe", "STRASSE").single().reason shouldBe UnsafeEntryReason.CaseDuplicate
        }

        test("skip a file that is also a directory, in either order") {
            skippedOf("a", "a/b").single().reason shouldBe UnsafeEntryReason.FileDirectoryConflict
            skippedOf("a/b", "a").single().reason shouldBe UnsafeEntryReason.FileDirectoryConflict
            skippedOf("a/b", "a/b/").single().reason shouldBe UnsafeEntryReason.FileDirectoryConflict
        }

        test("accept a directory entry after a file below it but not twice") {
            skippedOf("a/b", "a/").shouldBeEmpty()
            skippedOf("a/", "a/").single().reason shouldBe UnsafeEntryReason.Duplicate
        }
    }

    context("encodings") {
        test("decode names without the UTF-8 flag as code page 437") {
            val archive = open(
                zip {
                    entry("x") { rawName = ByteString(byteArrayOf('c'.code.toByte(), CP437_E_ACUTE)) }
                },
            )

            archive.names() shouldContainExactly listOf("c\u00E9")
        }

        test("decode names with the UTF-8 flag as UTF-8 and skip invalid ones") {
            val archive = open(
                zip {
                    entry(COMPOSED) { utf8() }
                    entry("bad") {
                        rawName = ByteString(byteArrayOf('b'.code.toByte(), INVALID_UTF8))
                        utf8()
                    }
                },
            )

            archive.names() shouldContainExactly listOf(COMPOSED)
            archive.index.skipped
                .single()
                .reason shouldBe UnsafeEntryReason.InvalidEncoding
        }

        test("show a skipped name escaped") {
            val skipped = skippedOf(REVERSED).single()

            skipped.toString() shouldNotContain "\u202E"
            skipped shouldBe SkippedEntry(
                position = 0,
                name = REVERSED,
                reason = UnsafeEntryReason.InvisibleCharacter,
            )
            skipped.equals(CONTENT) shouldBe false
            skipped.hashCode() shouldBe SkippedEntry(0, REVERSED, UnsafeEntryReason.InvisibleCharacter).hashCode()
        }
    }

    context("the tree") {
        test("finds nodes by their exact segments and lists children in order") {
            val tree = open(
                zip {
                    file(name = "b/2.txt", text = CONTENT)
                    file(name = "b/1.txt", text = CONTENT)
                    file(name = "a.txt", text = CONTENT)
                },
            ).index.tree

            tree.root.children.map { node -> node.name } shouldContainExactly listOf("a.txt", "b")
            tree.node(listOf("b", "1.txt"))?.entry?.name shouldBe "b/1.txt"
            tree.node(listOf("B", "1.txt")) shouldBe null
            tree.node(listOf("c")) shouldBe null
            tree.node(listOf("b"))?.isDirectory shouldBe true
            tree.node(emptyList()) shouldBe tree.root
        }
    }

    context("the flags of an entry") {
        test("mark it encrypted") {
            val archive = open(
                zip {
                    entry("secret") { flags = ZipEntryBuilder.ENCRYPTED_FLAG }
                },
            )

            archive.index.entries
                .single()
                .unsupported shouldBe UnsupportedFeature.Encryption
        }
    }
})

private fun UnsafeEntryReason?.shouldBeNullAnd() {
    this shouldBe null
}
