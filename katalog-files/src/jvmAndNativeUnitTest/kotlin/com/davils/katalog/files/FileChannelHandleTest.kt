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

import com.davils.katalog.files.internal.disk.FakeFile
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.milliseconds

private val SHORT_WAIT = 30.milliseconds
private val POLL = 5.milliseconds

class FileChannelHandleTest : FunSpec({
    val files = files {
        lockTimeout = SHORT_WAIT
        lockPollInterval = POLL
    }
    val path = FilePath.parse("a.txt", files.style)

    fun channelOver(handle: FileHandle): FileChannel =
        FileChannel(path = path, files = files, handle = handle, isAppending = false)

    context("locking a file without a key") {
        test("releases its locks without the table of the process") {
            val channel = channelOver(FakeFile(lock = Raw.Ok(LockHandle { done })))

            val released = channel.lock().getOrThrow()
            released.release().getOrThrow()
            val dropped = channel.tryLock().getOrThrow()
            channel.close()

            released.isValid shouldBe false
            dropped?.isValid shouldBe false
        }

        test("times out while the system refuses the lock") {
            val channel = channelOver(FakeFile())

            channel.tryLock().getOrThrow() shouldBe null
            channel.lock() shouldFailWith FileError.Timeout
            channel.close()
        }
    }

    context("failing to lock") {
        test("passes on a failure to read the attributes") {
            val channel = channelOver(FakeFile(found = FileError.AccessDenied.failed()))

            channel.lock() shouldFailWith FileError.AccessDenied
            channel.close()
        }

        test("refuses a negative position or size") {
            val channel = channelOver(FakeFile())

            shouldThrow<IllegalArgumentException> { channel.tryLock(size = -1) }
            shouldThrow<IllegalArgumentException> { channel.tryLock(position = -1) }
            channel.close()
        }
    }

    context("checking ranges") {
        test("refuses a negative offset, a negative length and a range past the array") {
            val channel = channelOver(FakeFile())
            val target = ByteArray(1)

            shouldThrow<IllegalArgumentException> { channel.read(position = 0, target = target, offset = -1) }
            shouldThrow<IllegalArgumentException> { channel.read(position = 0, target = target, length = -1) }
            shouldThrow<IllegalArgumentException> { channel.write(position = 0, source = target, offset = 2) }
            channel.close()
        }
    }
})
