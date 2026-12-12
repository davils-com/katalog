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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

private val PATIENCE = 30.seconds

class FileWatchTest : FunSpec({
    onEveryBackend { files ->
        context("watching a directory") {
            test("reports a created file") {
                files.scratch { directory ->
                    val started = watch(directory).getOrThrow()
                    started.use { watch ->
                        val created = directory.resolve("a.txt")
                        file(created)

                        val event = withTimeout(PATIENCE) { watch.events().first { it.path == created } }

                        (event is WatchEvent.Created || event is WatchEvent.Modified) shouldBe true
                        event.toString().isNotEmpty() shouldBe true
                    }
                }
            }

            test("reports a deleted file") {
                files.scratch { directory ->
                    val path = file(directory.resolve("a.txt"))
                    val started = watch(directory).getOrThrow()
                    started.use { watch ->
                        delete(path).getOrThrow()

                        val event = withTimeout(PATIENCE) { watch.events().first { it is WatchEvent.Deleted } }

                        event.path shouldBe path
                    }
                }
            }

            test("reports a file in a directory created below a recursive watch") {
                files.scratch { directory ->
                    val started = watch(directory, isRecursive = true).getOrThrow()
                    started.use { watch ->
                        val sub = directory(directory.resolve("sub"))
                        withTimeout(PATIENCE) { watch.events().first { it.path == sub } }
                        val nested = file(sub.resolve("b.txt"))

                        withTimeout(PATIENCE) { watch.events().first { it.path == nested } }.path shouldBe nested
                    }
                }
            }

            test("ends once closed and refuses a file") {
                files.scratch { directory ->
                    val watch = watch(directory).getOrThrow()
                    watch.close()
                    watch.close()

                    watch.isOpen shouldBe false
                    watch.next() shouldFailWith FileError.Closed
                    watch.toString() shouldStartWith "FileWatch("
                    watch(file(directory.resolve("a"))) shouldFailWith FileError.NotDirectory
                }
            }
        }
    }
})
