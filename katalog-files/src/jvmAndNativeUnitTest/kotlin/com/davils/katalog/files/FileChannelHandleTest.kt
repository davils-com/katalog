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
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.milliseconds

private val SHORT_WAIT = 30.milliseconds
private val POLL = 5.milliseconds

class FileChannelHandleTest : FunSpec({
    val disk = disk {
        locks {
            timeout = SHORT_WAIT
            pollInterval = POLL
        }
    }
    val file = disk.file("a.txt")

    fun channelOver(handle: FileHandle): FileChannel =
        FileChannel(spot = file.spot, handle = handle, isAppending = false)

    context("locking a file without a key") {
        test("releases its locks without the table of the process") {
            val channel = channelOver(FakeFile(lock = Raw.Ok(LockHandle { done })))

            val released = channel.lock()
            released.release()
            val dropped = channel.tryLock()
            channel.close()

            released.isValid.shouldBeFalse()
            dropped?.isValid shouldBe false
        }

        test("times out while the system refuses the lock") {
            val channel = channelOver(FakeFile())

            channel.tryLock().shouldBeNull()
            failing(FileError.Timeout) { channel.lock() }
            channel.close()
        }

        test("passes on a failure to release") {
            val channel = channelOver(FakeFile(lock = Raw.Ok(LockHandle { FileError.Failed.failed() })))

            val lock = channel.lock()
            failing(FileError.Failed) { lock.release() }
            lock.close()
            channel.close()
        }
    }

    context("failing to lock") {
        test("passes on a failure to read the attributes") {
            val channel = channelOver(FakeFile(found = FileError.AccessDenied.failed()))

            failing(FileError.AccessDenied) { channel.lock() }
            channel.close()
        }

        test("refuses a negative position or size") {
            val channel = channelOver(FakeFile())

            shouldThrow<IllegalArgumentException> { channel.tryLock(size = -1) }
            shouldThrow<IllegalArgumentException> { channel.tryLock(at = -1) }
            channel.close()
        }
    }

    context("checking ranges") {
        test("refuses a negative offset, a negative length and a range past the array") {
            val channel = channelOver(FakeFile())
            val target = ByteArray(1)

            shouldThrow<IllegalArgumentException> { channel.read(at = 0, into = target, offset = -1) }
            shouldThrow<IllegalArgumentException> { channel.read(at = 0, into = target, length = -1) }
            shouldThrow<IllegalArgumentException> { channel.write(at = 0, from = target, offset = 2) }
            channel.close()
        }
    }
})
