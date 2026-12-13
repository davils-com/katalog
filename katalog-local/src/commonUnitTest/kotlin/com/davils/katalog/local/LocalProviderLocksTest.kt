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

package com.davils.katalog.local

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val notes: RelativePath = RelativePath.parse(NOTES)

class LocalProviderLocksTest : FunSpec({
    context("an exclusive lock") {
        test("excludes every other lock of the file until it is released") {
            written { written ->
                val held = written.provider.lock(notes, isShared = false, timeout = 1.seconds).valueOf()

                val exclusive = written.provider.lock(notes, isShared = false, timeout = 50.milliseconds)
                val shared = written.provider.lock(notes, isShared = true, timeout = 50.milliseconds)

                exclusive.failureOf() shouldBe FileFailure.Locked
                shared.failureOf() shouldBe FileFailure.Locked
                held.isShared shouldBe false
                val waiting = coroutineScope {
                    val next = async(start = CoroutineStart.UNDISPATCHED) {
                        written.provider.lock(notes, isShared = false, timeout = 5.seconds)
                    }
                    delay(50.milliseconds)
                    held.release()
                    next.await().valueOf()
                }
                waiting.isHeld shouldBe true
                waiting.release()
            }
        }

        test("stops waiting when its caller is cancelled") {
            written { written ->
                val held = written.provider.lock(notes, isShared = false, timeout = 1.seconds).valueOf()

                coroutineScope {
                    val waiting = launch { written.provider.lock(notes, isShared = false, timeout = 30.seconds) }
                    delay(50.milliseconds)
                    waiting.cancelAndJoin()
                }

                held.release()
                val again = written.provider.lock(notes, isShared = false, timeout = 1.seconds)
                again.valueOf().release()
            }
        }
    }

    context("shared locks") {
        test("hold together and are released with the provider") {
            written { written ->
                val first = written.provider.lock(notes, isShared = true, timeout = 1.seconds).valueOf()
                val second = written.provider.lock(notes, isShared = true, timeout = 1.seconds).valueOf()

                first.isShared shouldBe true
                written.provider.close()

                first.isHeld shouldBe false
                second.isHeld shouldBe false
            }
        }
    }

    context("a lock") {
        test("is refused on a directory and on a missing file") {
            written { written ->
                written.provider.createDirectory(RelativePath.parse("dir")).valueOf()

                val provider = written.provider
                val directory = provider.lock(path = RelativePath.parse("dir"), isShared = true, timeout = 1.seconds)
                val missing = provider.lock(path = RelativePath.parse("x"), isShared = true, timeout = 1.seconds)
                val wrongKind = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)

                directory.failureOf() shouldBe wrongKind
                missing.failureOf() shouldBe FileFailure.NotFound
            }
        }
    }
})
