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

import com.davils.kore.core.size.bytes
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val QUICK = 10.milliseconds
private val SETTLE = 100.milliseconds
private val PATIENCE = 30.seconds
private const val LOG: String = "log.txt"

private suspend fun Flow<String>.collecting(count: Int, action: suspend () -> Unit): List<String> =
    withTimeout(PATIENCE) {
        coroutineScope {
            val found = async(start = CoroutineStart.UNDISPATCHED) { take(count).toList() }
            action()
            found.await()
        }
    }

class FollowTest : FunSpec({
    onEveryBackend { disk ->
        context("following a file") {
            test("emits the lines appended after the start and holds a line until it ends") {
                disk.scratch { directory ->
                    val file = directory.written(LOG, text = "old\n")

                    val lines = file.follow(interval = QUICK).collecting(count = 2) {
                        file.append("new\npartial")
                        delay(SETTLE)
                        file.append(" end\n")
                    }

                    lines shouldContainExactly listOf("new", "partial end")
                }
            }

            test("emits the existing lines first when asked") {
                disk.scratch { directory ->
                    val file = directory.written(LOG, text = "old\n")

                    val lines = file.follow(fromStart = true, interval = QUICK).collecting(count = 2) {
                        file.appendLine("new")
                    }

                    lines shouldContainExactly listOf("old", "new")
                }
            }

            test("starts again at the top of a file cut in place") {
                disk.scratch { directory ->
                    val file = directory.written(LOG, text = "first line\n")

                    val lines = file.follow(fromStart = true, interval = QUICK).collecting(count = 2) {
                        delay(SETTLE)
                        file.write("cut\n") { fast() }
                    }

                    lines shouldContainExactly listOf("first line", "cut")
                }
            }

            test("follows a replaced file and waits for a deleted one").config(enabledIf = { disk.hasKeys }) {
                disk.scratch { directory ->
                    val file = directory.written(LOG, text = "first\n")

                    val lines = file.follow(fromStart = true, interval = QUICK).collecting(count = 3) {
                        delay(SETTLE)
                        file.delete()
                        delay(SETTLE)
                        file.write("second\n")
                        delay(SETTLE)
                        file.write("third\n")
                    }

                    lines shouldContainExactly listOf("first", "second", "third")
                }
            }

            test("reports a missing file and refuses an interval that is not positive") {
                disk.scratch { directory ->
                    val missing = directory.file("missing")
                    failing(FileError.NotFound) { missing.follow().first() }
                    shouldThrow<IllegalArgumentException> { directory.file(LOG).follow(interval = Duration.ZERO) }
                }
            }
        }

        context("reading lines lazily") {
            test("refuses a line beyond the limit, which a read of the whole file leaves to its own limit") {
                disk.limited { maxLineLength = 4.bytes }.scratch { directory ->
                    val file = directory.written(LOG, text = "ab\nlonger line\n")

                    failing(FileError.LimitExceeded) { file.lines().toList() }
                    failing(FileError.LimitExceeded) { file.follow(fromStart = true).toList() }
                    file.readLines() shouldContainExactly listOf("ab", "longer line")
                    val missing = directory.file("missing")
                    failing(FileError.NotFound) { missing.lines().toList() }
                }
            }
        }
    }
})
