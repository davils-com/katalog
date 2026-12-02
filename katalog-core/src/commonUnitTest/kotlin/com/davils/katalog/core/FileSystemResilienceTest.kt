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
import com.davils.katalog.core.fixture.FailingProvider
import com.davils.katalog.core.fixture.HangingProvider
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.ThrowingProvider
import com.davils.katalog.core.fixture.memory
import com.davils.katalog.core.fixture.onlyProblem
import com.davils.katalog.core.fixture.problem
import com.davils.katalog.core.fixture.usingFiles
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.yield
import kotlin.time.Duration.Companion.seconds

private val TIMEOUT = 2.seconds

class FileSystemResilienceTest : FunSpec({
    coroutineTestScope = true

    context("the timeout of a mount") {
        test("cancels a call that takes too long") {
            usingFiles(block = {
                mount(MEMORY) {
                    provider = HangingProvider()
                    timeout = TIMEOUT
                }
            }) { files ->
                files.stat(memory("a")).problem shouldBe FileFailure.TimedOut(TIMEOUT)
                files.list(memory("a")).problem shouldBe FileFailure.TimedOut(TIMEOUT)
            }
        }

        test("bounds the wait for every chunk of a read") {
            usingFiles(block = {
                mount(MEMORY) {
                    provider = HangingProvider()
                    timeout = TIMEOUT
                }
            }) { files ->
                files.read(memory("a")).onlyProblem() shouldBe FileFailure.TimedOut(TIMEOUT)
            }
        }
    }

    context("the bulkhead of a mount") {
        test("refuses a call that finds no place in time") {
            usingFiles(block = {
                mount(MEMORY) {
                    provider = HangingProvider()
                    concurrency = 1
                    timeout = TIMEOUT
                }
            }) { files ->
                val first = async(start = CoroutineStart.UNDISPATCHED) { files.stat(memory("a")) }
                yield()
                val second = files.read(memory("b")).onlyProblem()
                second shouldBe FileFailure.Overloaded
                first.await().problem shouldBe FileFailure.TimedOut(TIMEOUT)
            }
        }
    }

    context("a provider that throws") {
        test("is contained and never shows its message") {
            val provider = ThrowingProvider()
            usingFiles(block = { mount(MEMORY) { this.provider = provider } }) { files ->
                val failure = files.stat(memory("a")).problem
                failure.shouldBeInstanceOf<FileFailure.Failed>()
                failure.toString() shouldNotContain ThrowingProvider.SECRET
                val problem = files.read(memory("a")).onlyProblem()
                problem.shouldBeInstanceOf<FileFailure.Failed>()
                files.unmount(MEMORY) shouldBe true
                provider.closes shouldBe 1
            }
        }
    }

    context("a provider that refuses a path outside its root") {
        test("reports the breach") {
            usingFiles(
                block = { mount(MEMORY) { provider = FailingProvider(FileFailure.ConfinementBreach) } },
            ) { files ->
                files.stat(memory("link/escape")).problem shouldBe FileFailure.ConfinementBreach
            }
        }
    }
})
