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

import com.davils.katalog.archive.fixture.MEMORY
import com.davils.katalog.archive.fixture.usingFiles
import com.davils.katalog.archive.fixture.zip
import com.davils.katalog.core.FileSystem
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.failureOrNull
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.readText
import com.davils.katalog.core.write
import com.davils.kore.core.size.DataSize
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val TEXT: String = "inside the archive"
private const val OUTER: String = "memory://outer.zip"
private const val JAR: String = "memory://tool.jar"
private const val DOC: String = "docs/a.md"
private const val INNER: String = "inner.jar"
private const val SMALL: Long = 16L
private const val LF: String = "\n"
private const val HOSTILE: String = "escape.txt"

private val FileResult<*>.problem: FileFailure? get() = failureOrNull()?.failure

private suspend fun FileSystem.put(path: String, bytes: ByteArray) {
    write(Path.parse(path), ByteString(bytes)).getOrThrow()
}

private fun inner(): ByteArray = zip { file(name = DOC, text = TEXT) }

private fun outer(isDeflated: Boolean): ByteArray = zip {
    entry(INNER) {
        data = ByteString(inner())
        if (isDeflated) deflated()
    }
}

private fun jar(manifest: String): ByteArray = zip { file(name = JarManifest.PATH, text = manifest) }

class ArchiveFileSystemTest : FunSpec({
    coroutineTestScope = true

    context("a ZIP archive on a mount") {
        test("is read and listed through the opener") {
            usingFiles { files ->
                files.put(OUTER, inner())

                files.readText(Path.parse("$OUTER!/$DOC")).getOrThrow() shouldBe TEXT
                val listed = files.list(Path.parse("$OUTER!/docs")).getOrThrow()

                listed.map { entry -> entry.name } shouldContainExactly listOf("a.md")
            }
        }

        test("is mounted as the root of a scheme") {
            usingFiles { files ->
                files.put(OUTER, inner())
                val mounted = files.mount(Scheme.of("bundle")) { archive(Path.parse(OUTER)) }
                mounted.getOrThrow()

                files.readText(Path.parse("bundle://$DOC")).getOrThrow() shouldBe TEXT
            }
        }

        test("counts the entries it left out on its mount and never shows their names") {
            usingFiles { files ->
                files.put(
                    OUTER,
                    zip {
                        file(name = "../$HOSTILE", text = TEXT)
                        file(name = "/$HOSTILE", text = TEXT)
                        file(name = DOC, text = TEXT)
                    },
                )
                val mounted = files.mount(Scheme.of("bundle")) { archive(Path.parse(OUTER)) }.getOrThrow()

                mounted.skippedEntries shouldBe 2
                files.readText(Path.parse("bundle://$DOC")).getOrThrow() shouldBe TEXT
                val listed = files.list(Path.parse("bundle://")).getOrThrow()
                listed.map { entry -> entry.name } shouldContainExactly listOf("docs")
                mounted.toString().contains(HOSTILE) shouldBe false
            }
        }

        test("holds archives nested in it, stored or deflated") {
            usingFiles { files ->
                files.put(OUTER, outer(isDeflated = false))
                files.put("memory://deflated.zip", outer(isDeflated = true))

                files.readText(Path.parse("$OUTER!/$INNER!/$DOC")).getOrThrow() shouldBe TEXT
                files.readText(Path.parse("memory://deflated.zip!/$INNER!/$DOC")).getOrThrow() shouldBe TEXT
            }
        }

        test("refuses a deflated nested archive larger than the memory allows") {
            val opener = zipOpener(zipLimits { maxInMemorySize = DataSize(SMALL) })
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(opener)
            }) { files ->
                files.put(OUTER, outer(isDeflated = true))

                files.readText(Path.parse("$OUTER!/$INNER!/$DOC")).problem shouldBe FileFailure.LimitExceeded(
                    FileLimit.FileSize,
                    actual = inner().size.toLong(),
                    allowed = SMALL,
                )
            }
        }

        test("is read under the archive limits of the file system") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(zipOpener())
                limits { archive { maxEntries = 1 } }
            }) { files ->
                files.put(
                    OUTER,
                    zip {
                        file(name = DOC, text = TEXT)
                        file(name = "b.md", text = TEXT)
                    },
                )

                files.readText(Path.parse("$OUTER!/$DOC")).problem shouldBe
                    FileFailure.LimitExceeded(FileLimit.ArchiveEntries, actual = 2L, allowed = 1L)
            }
        }
    }

    context("the manifest of a JAR") {
        test("is read and parsed") {
            usingFiles { files ->
                files.put(JAR, jar("Main-Class: com.example.Main$LF"))

                files.manifest(Path.parse(JAR)).getOrThrow()?.mainClass shouldBe "com.example.Main"
            }
        }

        test("is null for an archive without one and a failure for a missing archive") {
            usingFiles { files ->
                files.put(OUTER, inner())

                files.manifest(Path.parse(OUTER)).getOrThrow() shouldBe null
                files.manifest(Path.parse("memory://missing.jar")).problem shouldBe FileFailure.NotFound
            }
        }

        test("is refused beyond its limits") {
            usingFiles { files ->
                files.put(JAR, jar("A: 1" + LF + LF + "B: 2" + LF))
                val few = zipLimits { maxManifestSections = 1 }
                val short = zipLimits { maxManifestLength = 1 }

                files.manifest(Path.parse(JAR), few).problem shouldBe
                    FileFailure.Corrupt("the manifest exceeds its limits")
                files.manifest(Path.parse(JAR), short).problem shouldBe
                    FileFailure.LimitExceeded(FileLimit.FileSize, actual = 4L, allowed = 3L)
            }
        }

        test("hands on a failure of the read") {
            usingFiles { files ->
                files.put(
                    JAR,
                    zip {
                        entry(JarManifest.PATH) {
                            text = "Main-Class: x"
                            crc = 1
                        }
                    },
                )

                files.manifest(Path.parse(JAR)).problem shouldBe
                    FileFailure.Corrupt("the ZIP archive is corrupt: checksum mismatch")
            }
        }
    }
})
