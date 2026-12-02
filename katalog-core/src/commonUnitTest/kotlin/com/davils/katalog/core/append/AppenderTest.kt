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

import com.davils.katalog.core.appender
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.getOrThrow
import com.davils.katalog.core.fixture.FailingChannel
import com.davils.katalog.core.fixture.FailingFlushes
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.other
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.sumOf
import com.davils.katalog.core.fixture.usingFiles
import com.davils.katalog.core.fixture.values
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.lines
import com.davils.katalog.core.memory.memory
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.AppendableProvider
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.readText
import com.davils.katalog.core.writeText
import com.davils.kollect.core.meterRegistry
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val LOG: String = "logs/app.log"
private const val ROTATED_SIZE: Long = 10L
private const val SMALL: Long = 8L
private const val SHORT_LINE: Int = 4
private const val WRITERS: Int = 8
private const val FULL: Long = 4L
private const val FIRST_ROTATED: String = "logs/app.1.log"

private const val TAB_LINE: String = "a\tb"
private const val LINE_LENGTH: Long = 5L
private const val GROWN_SIZE: Long = 9L
private const val APPENDED: Double = 3.0
private const val FLUSHED_SIZE: Long = 6L
private val ALL_LINES: List<String> = listOf("one", TAB_LINE, "two", "three")
private val CONTENT: String = ALL_LINES.joinToString(separator = "\n")
private val FORGING: List<String> =
    listOf("a\nb", "a\rb", "a\u0000b", "a\u0085b", "a\u2028b", "a\u2029b", "\uD800", "\uD800a", "a\uDC00", "\uDC00")

class AppenderTest : FunSpec({
    coroutineTestScope = true

    context("appending") {
        test("appends lines, text and bytes and reads them back") {
            usingFiles { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                log.appendLine("one").getOrThrow()
                log.appendLine(TAB_LINE).getOrThrow()
                log.append("two\n".encodeToByteString()).getOrThrow()
                log.appendText("three").getOrThrow()
                log.size shouldBe CONTENT.length.toLong()
                log.path shouldBe memory(LOG)
                log.configuration.rotation shouldBe null
                log.toString() shouldBe "Appender(\"memory://logs/app.log\", size=${log.size}, isClosed=false)"
                log.close().getOrThrow()
                files.readText(memory(LOG)).getOrThrow() shouldBe CONTENT
                files.lines(memory(LOG)).values() shouldBe ALL_LINES
            }
        }

        test("refuses a line that could forge another one") {
            usingFiles { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                FORGING.forEach { line ->
                    shouldThrow<IllegalArgumentException> { log.appendLine(line) }
                }
                log.appendLine("\uD83D\uDE00").getOrThrow()
                log.size shouldBe "\uD83D\uDE00\n".encodeToByteString().size.toLong()
            }
        }

        test("refuses a line longer than the limit of the mount") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxLineLength = SHORT_LINE }
                }
            }) { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                log.appendLine("12345").problem shouldBe FileFailure.LimitExceeded(
                    limit = FileLimit.LineLength,
                    actual = LINE_LENGTH,
                    allowed = SHORT_LINE.toLong(),
                )
                log.appendLine("1234").getOrThrow()
            }
        }

        test("stops at the largest file of the mount without a rotation") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxFileSize = SMALL }
                }
            }) { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                log.appendText("123456").getOrThrow()
                log.appendText("789").problem shouldBe FileFailure.LimitExceeded(
                    limit = FileLimit.FileSize,
                    actual = GROWN_SIZE,
                    allowed = SMALL,
                )
                log.close()
                files.readText(memory(LOG)).getOrThrow() shouldBe "123456"
            }
        }

        test("keeps the appends of several coroutines whole") {
            usingFiles { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                coroutineScope {
                    (0 until WRITERS).map { writer -> async { log.appendLine("writer $writer") } }.awaitAll()
                }
                val lines = files.lines(memory(LOG)).values()
                lines.sorted() shouldBe (0 until WRITERS).map { writer -> "writer $writer" }
            }
        }

        test("counts the appended bytes") {
            val registry = meterRegistry()
            usingFiles(block = {
                mount(MEMORY) { memory() }
                meters = registry
            }) { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                log.appendText("abc").getOrThrow()
                registry.sumOf("katalog.bytes", "memory", "append") shouldBe APPENDED
                registry.sumOf("katalog.operations", "memory", "append", "ok") shouldBe 1.0
            }
        }
    }

    context("flushing") {
        test("flushes after the interval and records the file in the snapshot") {
            usingFiles { files ->
                files.list(Path.root(MEMORY))
                val log = files.appender(memory("app.log")) { flush = FlushPolicy.Every(1.seconds) }.getOrThrow()
                log.appendText("abc").getOrThrow()
                log.appendText("def").getOrThrow()
                delay(2.seconds)
                files.snapshot.find(memory("app.log"))?.run { attributes.size } shouldBe FLUSHED_SIZE
            }
        }

        test("flushes on every append, on demand and on close") {
            usingFiles { files ->
                val each = files.appender(memory("each.log")) { flush = FlushPolicy.EachAppend }.getOrThrow()
                each.appendText("a").getOrThrow()
                val closing = files.appender(memory("closing.log")) { flush = FlushPolicy.OnClose }.getOrThrow()
                closing.appendText("b").getOrThrow()
                closing.flush().getOrThrow()
                closing.close().getOrThrow()
                files.readText(memory("closing.log")).getOrThrow() shouldBe "b"
            }
        }

        test("does nothing when the interval ends after an explicit flush") {
            usingFiles { files ->
                val log = files.appender(memory(LOG)) { flush = FlushPolicy.Every(1.seconds) }.getOrThrow()
                log.appendText("abc").getOrThrow()
                log.flush().getOrThrow()
                delay(2.seconds)
                log.appendText("d").getOrThrow()
                log.close().getOrThrow()
                files.readText(memory(LOG)).getOrThrow() shouldBe "abcd"
            }
        }

        test("reports a flush and a close that failed") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { provider = FailingFlushes() }
            }) { files ->
                val log = files.appender(other(LOG)) { flush = FlushPolicy.OnClose }.getOrThrow()
                log.appendText("abc").getOrThrow()
                log.flush().problem shouldBe FailingChannel.NO_FLUSH
                log.close().problem shouldBe FailingChannel.NO_FLUSH
                log.isClosed shouldBe true
            }
        }

        test("are values") {
            val onClose = AppenderConfiguration(FlushPolicy.OnClose, rotation = null)
            onClose shouldBe AppenderConfiguration(FlushPolicy.OnClose, rotation = null)
            onClose.hashCode() shouldBe AppenderConfiguration(FlushPolicy.OnClose, rotation = null).hashCode()
            (onClose == AppenderConfiguration(FlushPolicy.EachAppend, rotation = null)) shouldBe false
            onClose.equals(FlushPolicy.OnClose) shouldBe false
            onClose.toString() shouldBe "AppenderConfiguration(flush=OnClose, rotation=none)"
            val rotated = AppenderConfiguration(FlushPolicy.Every(1.seconds), Rotation.DEFAULT)
            rotated.toString() shouldBe
                "AppenderConfiguration(flush=Every(1s), rotation=Rotation(maxSize=10485760, keep=5))"
            FlushPolicy.Every(1.seconds) shouldBe FlushPolicy.Every(1.seconds)
            FlushPolicy.Every(1.seconds).hashCode() shouldBe FlushPolicy.Every(1.seconds).hashCode()
            FlushPolicy.EachAppend.toString() shouldBe "EachAppend"
            Rotation.DEFAULT shouldBe RotationBuilder().build()
            val built = RotationBuilder().build()
            Rotation.DEFAULT.hashCode() shouldBe built.hashCode()
        }

        test("refuses an interval that is not positive") {
            usingFiles { files ->
                shouldThrow<ValidationException> {
                    files.appender(memory(LOG)) { flush = FlushPolicy.Every(Duration.ZERO) }
                }
            }
        }
    }

    context("rotating") {
        test("renames the full file, shifts the older ones and keeps as many as declared") {
            usingFiles { files ->
                val opened = files.appender(memory(LOG)) {
                    rotation {
                        maxSize = ROTATED_SIZE
                        keep = 2
                    }
                }
                val log = opened.getOrThrow()
                listOf("aaaaa", "bbbbb", "ccccc", "ddddd").forEach { line -> log.appendLine(line).getOrThrow() }
                log.close().getOrThrow()
                files.readText(memory(LOG)).getOrThrow() shouldBe "ddddd\n"
                files.readText(memory(FIRST_ROTATED)).getOrThrow() shouldBe "ccccc\n"
                files.readText(memory("logs/app.2.log")).getOrThrow() shouldBe "bbbbb\n"
                files.readText(memory("logs/app.3.log")).problem shouldBe FileFailure.NotFound
                log.configuration.rotation shouldBe Rotation(maxSize = ROTATED_SIZE, keep = 2)
            }
        }

        test("appends to the full file again after a rotation that failed") {
            usingFiles { files ->
                files.writeText(memory("logs/app.1.log/inside"), "x")
                val opened = files.appender(memory(LOG)) {
                    rotation {
                        maxSize = FULL
                        keep = 1
                    }
                }
                val log = opened.getOrThrow()
                log.appendText("12345").getOrThrow()
                log.appendText("6").problem shouldBe FileFailure.NotEmpty
                log.size shouldBe 0L
                files.delete(memory(FIRST_ROTATED), isRecursive = true).getOrThrow()
                log.appendText("7").getOrThrow()
                log.appendText("8").getOrThrow()
                log.close().getOrThrow()
                files.readText(memory(FIRST_ROTATED)).getOrThrow() shouldBe "123457"
                files.readText(memory(LOG)).getOrThrow() shouldBe "8"
            }
        }

        test("numbers a name without an extension at its end") {
            usingFiles { files ->
                val log = files.appender(memory("journal")) { rotation { maxSize = 1L } }.getOrThrow()
                log.appendText("a").getOrThrow()
                log.appendText("b").getOrThrow()
                files.readText(memory("journal.1")).getOrThrow() shouldBe "a"
            }
        }

        test("refuses a rotation the access rules or the provider do not allow") {
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    access { deny("logs/app.2.log", FileOperation.Delete) }
                }
                mount(OTHER) { provider = object : AppendableProvider by memoryProvider() {} }
            }) { files ->
                val denied = files.appender(memory(LOG)) { rotation { keep = 2 } }
                denied.problem.shouldBeInstanceOf<FileFailure.AccessDenied>().operation shouldBe FileOperation.Delete
                val immovable = files.appender(other(LOG)) { rotation { } }
                immovable.problem shouldBe FileFailure.Unsupported(FileOperation.Move)
                files.appender(Path.root(MEMORY)) { rotation { } }.problem shouldBe
                    FileFailure.Unsupported(FileOperation.Write)
            }
        }

        test("refuses a rotation that breaks a rule") {
            usingFiles { files ->
                shouldThrow<ValidationException> { files.appender(memory(LOG)) { rotation { keep = 0 } } }
                Rotation.DEFAULT.toString() shouldBe "Rotation(maxSize=10485760, keep=5)"
            }
        }
    }

    context("closing") {
        test("closes once and answers unavailable afterwards") {
            usingFiles { files ->
                val log = files.appender(memory(LOG)).getOrThrow()
                log.close().getOrThrow()
                log.close().getOrThrow()
                log.isClosed shouldBe true
                log.appendText("x").problem shouldBe FileFailure.Unavailable("the appender was closed")
                log.flush().problem shouldBe FileFailure.Unavailable("the appender was closed")
            }
        }

        test("is closed with its mount and its file system") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { memory() }
            }) { files ->
                val onOther = files.appender(other(LOG)).getOrThrow()
                val onMemory = files.appender(memory(LOG)).getOrThrow()
                onOther.appendText("a").getOrThrow()
                files.unmount(OTHER)
                onOther.isClosed shouldBe true
                files.close()
                onMemory.isClosed shouldBe true
                files.appender(memory(LOG)).problem shouldBe FileFailure.Unavailable("the file system was closed")
            }
        }

        test("answers unsupported where the provider cannot append") {
            usingFiles(block = {
                mount(MEMORY) { memory() }
                mount(OTHER) { provider = object : FileProvider by memoryProvider() {} }
            }) { files ->
                files.appender(other(LOG)).problem shouldBe FileFailure.Unsupported(FileOperation.Write)
            }
        }
    }
})
