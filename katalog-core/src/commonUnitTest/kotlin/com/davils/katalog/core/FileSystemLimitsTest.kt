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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.incomplete
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.Path
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.encodeToByteString

private const val SIZE: Long = 8L
private const val EXACT: String = "12345678"
private const val OVER: String = "123456789"
private const val ENTRIES: Int = 3
private const val PATH_LENGTH: Int = 20
private const val DEPTH: Int = 2

class FileSystemLimitsTest : FunSpec({
    coroutineTestScope = true

    context("the largest file") {
        test("is written at the limit and refused one byte past it, also when the chunks never end") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxFileSize = SIZE }
                }
            }) { files ->
                files.writeText(memory("a"), EXACT).getOrThrow().size shouldBe SIZE
                files.writeText(memory("b"), OVER).problem shouldBe FileFailure.LimitExceeded(
                    limit = FileLimit.FileSize,
                    actual = 9L,
                    allowed = SIZE,
                )
                files.exists(memory("b")).getOrThrow() shouldBe false
                val endless = flow { while (true) emit(EXACT.encodeToByteString()) }
                files.write(memory("c"), endless).problem.shouldBeInstanceOf<FileFailure.LimitExceeded>()
                val appended = files.writeText(memory("a"), "1", WriteMode.Append)
                appended.problem.shouldBeInstanceOf<FileFailure.LimitExceeded>()
                files.readText(memory("a")).getOrThrow() shouldBe EXACT
            }
        }

        test("stops a read one byte past it") {
            val provider = memoryProvider()
            provider.put(path = "big", text = OVER)
            provider.put(path = "exact", text = EXACT)
            usingFiles(block = {
                mount(MEMORY) {
                    memory(provider)
                    limits { maxFileSize = SIZE }
                }
            }) { files ->
                files.readText(memory("exact")).getOrThrow() shouldBe EXACT
                val chunks = files.read(memory("big")).toList()
                chunks.last().problem.shouldBeInstanceOf<FileFailure.LimitExceeded>()
            }
        }
    }

    context("the entries of a listing") {
        test("are taken at the limit and refused one past it") {
            val provider = memoryProvider()
            repeat(ENTRIES) { index -> provider.put(path = "full/f$index", text = "x") }
            repeat(ENTRIES + 1) { index -> provider.put(path = "over/f$index", text = "x") }
            usingFiles(block = {
                mount(MEMORY) {
                    memory(provider)
                    limits { maxEntries = ENTRIES }
                }
            }) { files ->
                files.list(memory("full")).getOrThrow().size shouldBe ENTRIES
                files.list(memory("over")).problem shouldBe
                    FileFailure.LimitExceeded(
                        limit = FileLimit.Entries,
                        actual = ENTRIES + 1L,
                        allowed = ENTRIES.toLong(),
                    )
            }
        }
    }

    context("the paths") {
        test("are refused past their length, their depth and the nesting of archives") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits {
                        maxPathLength = PATH_LENGTH
                        maxDepth = DEPTH
                        archive { maxNesting = 1 }
                    }
                }
            }) { files ->
                files.stat(memory("a".repeat(PATH_LENGTH - "memory://".length))).problem shouldBe FileFailure.NotFound
                files.stat(memory("a".repeat(PATH_LENGTH))).problem.shouldBeInstanceOf<FileFailure.LimitExceeded>()
                files.stat(memory("a/b")).problem shouldBe FileFailure.NotFound
                val stated = files.stat(memory("a/b/c"))
                stated.problem shouldBe FileFailure.LimitExceeded(limit = FileLimit.Depth, actual = 3L, allowed = 2L)
                val stated2 = files.stat(Path.parse("memory://a!/b!/c"))
                stated2.problem shouldBe FileFailure.LimitExceeded(limit = FileLimit.Depth, actual = 3L, allowed = 2L)
                files.stat(Path.parse("memory://a!/b")).problem.shouldBeInstanceOf<FileFailure.NotFound>()
            }
        }
    }

    context("the budgets of an operation") {
        test("stop a recursive deletion, a copy and a walk after the most entries") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxOperationEntries = ENTRIES }
                }
            }) { files ->
                repeat(ENTRIES + 1) { index -> files.writeText(memory("tree/f$index"), "x") }
                val copied = files.copy(source = memory("tree"), target = memory("copy")).incomplete
                val only = copied.failures.single()
                only.failure.shouldBeInstanceOf<FileFailure.LimitExceeded>()
                val walked = files.walk(memory("tree")).toList()
                walked.last().problem.shouldBeInstanceOf<FileFailure.Incomplete>()
                val deleted = files.delete(memory("tree"), isRecursive = true).incomplete
                deleted.completed shouldBe ENTRIES - 1
            }
        }

        test("stops a copy after the most bytes") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxOperationBytes = SIZE }
                }
            }) { files ->
                files.writeText(memory("tree/a"), EXACT)
                files.writeText(memory("tree/b"), "1")
                val copied = files.copy(source = memory("tree"), target = memory("copy")).incomplete
                copied.failures.single().failure shouldBe FileFailure.LimitExceeded(
                    limit = FileLimit.OperationBytes,
                    actual = 9L,
                    allowed = SIZE,
                )
            }
        }
    }
})
