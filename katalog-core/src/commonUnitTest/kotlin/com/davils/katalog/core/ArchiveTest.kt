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

package com.davils.katalog.core

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileException
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.LineArchiveOpener
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.ThrowingOpener
import com.davils.katalog.core.fixture.archiveOf
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList

private val DATA: Scheme = Scheme.of("data")
private const val BUNDLE: String = "memory://bundle.arc"
private const val INSIDE: String = "memory://bundle.arc!/inside.md"
private const val CONTENT: String = "inside"
private const val READERS: Int = 8

private const val INSIDE_MD: String = "inside.md"

class ArchiveTest : FunSpec({
    coroutineTestScope = true

    context("paths in archives") {
        test("read the entries of an archive through its opener") {
            val opener = LineArchiveOpener()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(opener)
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT, "dir/x.md" to "x"))
                files.readText(Path.parse(INSIDE)).getOrThrow() shouldBe CONTENT
                val listed = files.list(Path.parse("$BUNDLE!/")).getOrThrow()
                listed.map { entry -> entry.name } shouldBe listOf("dir", INSIDE_MD)
                files.entry(Path.parse("$BUNDLE!/dir/x.md")).getOrThrow().path shouldBe Path.parse("$BUNDLE!/dir/x.md")
                files.writeText(Path.parse(INSIDE), "x").problem shouldBe
                    FileFailure.AccessDenied(FileOperation.Write, AccessRefusal.ReadOnlyMount)
            }
        }

        test("open each archive once for readers that come together") {
            val opener = LineArchiveOpener()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(opener)
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                val texts = List(READERS) { async { files.readText(Path.parse(INSIDE)).getOrThrow() } }.awaitAll()
                texts.toSet() shouldBe setOf(CONTENT)
                opener.calls shouldBe 1
            }
        }

        test("open an archive again once it changed") {
            val opener = LineArchiveOpener()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(opener)
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                files.readText(Path.parse(INSIDE)).getOrThrow() shouldBe CONTENT
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to "changed"))
                files.readText(Path.parse(INSIDE)).getOrThrow() shouldBe "changed"
                opener.calls shouldBe 2
                opener.opened.first().isClosed shouldBe true
            }
        }

        test("keep an evicted archive open while a stream reads from it") {
            val opener = LineArchiveOpener()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(opener)
                maxOpenArchives = 1
                chunkSize = 1
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                files.write(Path.parse("memory://second.arc"), archiveOf("y" to "y"))
                val head = files.read(Path.parse(INSIDE))
                val first = head.take(1).toList()
                first.single().getOrThrow()
                val reading = files.read(Path.parse(INSIDE))
                val chunks = mutableListOf<String>()
                reading.collect { chunk ->
                    val bytes = chunk.getOrThrow()
                    chunks += bytes.toByteArray().decodeToString()
                    if (chunks.size == 1) files.readText(Path.parse("memory://second.arc!/y")).getOrThrow()
                }
                chunks.joinToString("") shouldBe CONTENT
                opener.opened.first().isClosed shouldBe true
            }
        }

        test("refuse a file no opener reads, an opener that throws and a directory") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(LineArchiveOpener())
            }) { files ->
                files.writeText(Path.parse("memory://plain.txt"), "plain")
                val stated = files.stat(Path.parse("memory://plain.txt!/x"))
                stated.problem shouldBe FileFailure.Unsupported(FileOperation.Read)
                files.createDirectory(Path.parse("memory://dir"))
                files.stat(Path.parse("memory://dir!/x")).problem.shouldBeInstanceOf<FileFailure.WrongKind>()
                files.stat(Path.parse("memory://missing!/x")).problem shouldBe FileFailure.NotFound
            }
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(ThrowingOpener())
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                files.stat(Path.parse(INSIDE)).problem.shouldBeInstanceOf<FileFailure.Failed>()
            }
        }

        test("open archives inside archives") {
            val opener = LineArchiveOpener()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(opener)
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf("x" to "x"))
                files.stat(Path.parse("$BUNDLE!/x!/y")).problem shouldBe FileFailure.Unsupported(FileOperation.Read)
            }
        }
    }

    context("archive mounts") {
        test("mount an archive of another mount read-only") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                opener(LineArchiveOpener())
            }) { files ->
                files.write(Path.parse(BUNDLE), archiveOf(INSIDE_MD to CONTENT))
                val mount = files.mount(DATA) { archive(Path.parse(BUNDLE)) }.getOrThrow()
                mount.isReadOnly shouldBe true
                mount.watcherState shouldBe null
                files.readText(Path.parse("data://inside.md")).getOrThrow() shouldBe CONTENT
                files.writeText(Path.parse("data://x"), "x").problem.shouldBeInstanceOf<FileFailure.AccessDenied>()
                files.unmount(DATA) shouldBe true
                val missing = files.mount(DATA) { archive(Path.parse("memory://missing.arc")) }
                missing.problem shouldBe FileFailure.NotFound
            }
        }

        test("fail the creation of a file system whose declared archive cannot be opened") {
            val failure = shouldThrow<FileException> {
                usingFiles(block = {
                    mount(MEMORY) { memory() }
                    mount(DATA) { archive(Path.parse("memory://missing.arc")) }
                }) { }
            }
            failure.failure shouldBe FileFailure.NotFound
        }
    }
})
