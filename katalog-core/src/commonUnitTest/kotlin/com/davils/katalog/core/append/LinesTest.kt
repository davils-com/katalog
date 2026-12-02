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

package com.davils.katalog.core.append

import com.davils.katalog.core.FileSystemBuilder
import com.davils.katalog.core.appender
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.StepClock
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.problems
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.fixture.values
import com.davils.katalog.core.follow
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.lines
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.write
import com.davils.katalog.core.writeText
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val LOG: String = "app.log"
private const val SHORT_LINE: Int = 4
private const val ROTATED_SIZE: Long = 10L

private const val BROKEN: String = "broken"
private const val TOO_LONG: Long = 5L
private const val FAR_TOO_LONG: Long = 6L
private const val FOLLOWED: Int = 3
private const val LONG_LINE: Int = 300
private const val ROTATED: String = "app.1.log"
private const val ONE: String = "one"
private const val TWO: String = "two"
private const val THREE: String = "three"
private val TEXT: String = listOf("$ONE\r", TWO, "", THREE).joinToString(separator = "\n")
private val NO_UTF8: FileFailure = FileFailure.Corrupt("a line is no valid UTF-8")
private val INVALID: ByteString = ByteString(0x61, 0xC3.toByte(), 0x28, 0x0A)

private val STEPPING: FileSystemBuilder.() -> Unit = {
    mount(MEMORY) {
        memory(memoryProvider { clock = StepClock() })
    }
}

private fun tooLong(actual: Long): FileFailure =
    FileFailure.LimitExceeded(limit = FileLimit.LineLength, actual = actual, allowed = SHORT_LINE.toLong())

class LinesTest : FunSpec({
    coroutineTestScope = true

    context("reading lines") {
        test("splits at line feeds, drops a carriage return before one and keeps the last line") {
            usingFiles { files ->
                files.writeText(memory(LOG), TEXT)
                files.lines(memory(LOG)).values() shouldBe listOf(ONE, TWO, "", THREE)
                files.writeText(memory("empty"), "")
                files.lines(memory("empty")).values() shouldBe emptyList()
                files.writeText(memory("ended"), "$ONE\n")
                files.lines(memory("ended")).values() shouldBe listOf(ONE)
            }
        }

        test("reads a line longer than the first buffer") {
            usingFiles { files ->
                val long = "x".repeat(LONG_LINE)
                files.writeText(memory(LOG), "$long\n$ONE")
                files.lines(memory(LOG)).values() shouldBe listOf(long, ONE)
            }
        }

        test("stops at a line that is too long or no valid UTF-8") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxLineLength = SHORT_LINE }
                }
            }) { files ->
                files.writeText(memory(LOG), "1234\n12345\nnever")
                val long = files.lines(memory(LOG)).toList()
                long.first().getOrThrow() shouldBe "1234"
                val problems = long.mapNotNull { result -> result.problem }
                problems shouldBe listOf(tooLong(TOO_LONG))
                files.writeText(memory("unended"), "123456")
                files.lines(memory("unended")).problems() shouldBe listOf(tooLong(FAR_TOO_LONG))
                files.write(memory(BROKEN), INVALID)
                files.lines(memory(BROKEN)).problems() shouldBe listOf(NO_UTF8)
                files.lines(memory("missing")).problems() shouldBe listOf(FileFailure.NotFound)
            }
        }
    }

    context("following") {
        test("emits the lines there are, then the lines appended later") {
            usingFiles { files ->
                files.writeText(memory(LOG), "$ONE\n")
                val following = files.follow(memory(LOG)).take(FOLLOWED)
                val followed = async { following.toList() }
                yield()
                val log = files.appender(memory(LOG)) { flush = FlushPolicy.EachAppend }.getOrThrow()
                delay(1.seconds)
                log.appendText("tw").getOrThrow()
                delay(1.seconds)
                log.appendText("o\nthree\n").getOrThrow()
                followed.await().map { line -> line.getOrThrow() } shouldBe listOf(ONE, TWO, THREE)
            }
        }

        test("starts at the end, waits for a missing file and follows a rotation") {
            usingFiles { files ->
                val following = files.follow(memory(LOG), isFromEnd = true).take(FOLLOWED)
                val followed = async { following.toList() }
                delay(1.seconds)
                val opened = files.appender(memory(LOG)) {
                    flush = FlushPolicy.EachAppend
                    rotation {
                        maxSize = ROTATED_SIZE
                        keep = 1
                    }
                }
                val log = opened.getOrThrow()
                delay(1.seconds)
                log.appendLine("aaaa").getOrThrow()
                delay(1.seconds)
                log.appendLine("bbbb").getOrThrow()
                log.appendLine("c").getOrThrow()
                followed.await().map { line -> line.getOrThrow() } shouldBe listOf("aaaa", "bbbb", "c")
            }
        }

        test("reads a file again from its start once it became smaller") {
            usingFiles(block = STEPPING) { files ->
                files.writeText(memory(LOG), "aaaa\n")
                files.writeText(memory(ROTATED), "unrelated\n")
                val following = files.follow(memory(LOG)).take(FOLLOWED)
                val followed = async { following.toList() }
                delay(1.seconds)
                files.writeText(memory(LOG), "b\n")
                delay(1.seconds)
                val log = files.appender(memory(LOG)).getOrThrow()
                log.appendLine("c").getOrThrow()
                log.close().getOrThrow()
                followed.await().map { line -> line.getOrThrow() } shouldBe listOf("aaaa", "b", "c")
            }
        }

        test("reads a file again from its start once it was created again") {
            usingFiles(block = STEPPING) { files ->
                files.writeText(memory(LOG), "a\n")
                val following = files.follow(memory(LOG)).take(2)
                val followed = async { following.toList() }
                delay(1.seconds)
                files.delete(memory(LOG))
                files.writeText(memory(LOG), "bbbbbbbb\n")
                followed.await().map { line -> line.getOrThrow() } shouldBe listOf("a", "bbbbbbbb")
            }
        }

        test("reads the rest of a rotated file and its unended last line") {
            usingFiles(block = STEPPING) { files ->
                files.writeText(memory(LOG), "aaaa\nbb")
                val following = files.follow(memory(LOG)).take(FOLLOWED)
                val followed = async { following.toList() }
                delay(1.seconds)
                files.move(source = memory(LOG), target = memory(ROTATED))
                val rotated = files.appender(memory(ROTATED)).getOrThrow()
                rotated.appendText("cc").getOrThrow()
                rotated.close().getOrThrow()
                files.writeText(memory(LOG), "d\n")
                followed.await().map { line -> line.getOrThrow() } shouldBe listOf("aaaa", "bbcc", "d")
            }
        }

        test("ends when the rest of a rotated file cannot be read") {
            usingFiles(block = STEPPING) { files ->
                files.writeText(memory(LOG), "aaaa\n")
                val followed = async { files.follow(memory(LOG)).toList() }
                delay(1.seconds)
                files.move(source = memory(LOG), target = memory(ROTATED))
                val rotated = files.appender(memory(ROTATED)).getOrThrow()
                rotated.append(INVALID).getOrThrow()
                rotated.close().getOrThrow()
                files.writeText(memory(LOG), "d\n")
                followed.await().mapNotNull { line -> line.problem } shouldBe listOf(NO_UTF8)
            }
        }

        test("ends with a failure other than a missing file") {
            usingFiles { files ->
                files.follow(memory(".katalog-x")).problems().size shouldBe 1
                files.write(memory(BROKEN), INVALID)
                files.follow(memory(BROKEN)).problems() shouldBe listOf(NO_UTF8)
                shouldThrow<IllegalArgumentException> { files.follow(memory(LOG), interval = Duration.ZERO) }
                val directory = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                files.follow(Path.root(MEMORY)).problems() shouldBe listOf(directory)
            }
        }
    }
})
