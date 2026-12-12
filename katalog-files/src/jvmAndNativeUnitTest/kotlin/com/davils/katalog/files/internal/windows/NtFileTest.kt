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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.OpenOption
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.windows.fixture.NtOpenedFile
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.present
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val FILE: String = "a.txt"
private const val TEXT: String = "content"
private const val MORE: String = "more"
private const val LENGTH: Int = 16
private const val SHORT: Long = 3
private const val END: Int = -1
private val READ: OpenRequest = OpenRequest.read(isFollowingLinks = true)
private val WRITE: OpenRequest = OpenRequest.of(setOf(OpenOption.Read, OpenOption.Write), permissions = null)
private val APPEND: OpenRequest = OpenRequest.of(setOf(OpenOption.Append), permissions = null)

class NtFileTest : FunSpec({
    context("reading") {
        test("reads at a position and reports the end of the file") {
            val target = ByteArray(LENGTH)
            val file = NtOpenedFile(READ, TEXT).file

            file.read(position = 1, target = target, offset = 0, length = LENGTH).ok() shouldBe TEXT.length - 1
            file.read(position = TEXT.length.toLong(), target = target, offset = 0, length = LENGTH).ok() shouldBe END
        }

        test("reads nothing for an empty range without asking the system") {
            val opened = NtOpenedFile(READ, TEXT)
            opened.fixture.api.fail("read", NtErrors.ERROR_ACCESS_DENIED)

            opened.file.read(position = 0, target = ByteArray(0), offset = 0, length = 0).ok() shouldBe 0
        }

        test("refuses a count beyond the requested length and passes on a failure") {
            val opened = NtOpenedFile(READ, TEXT)
            opened.fixture.api.reportedCount = LENGTH + 1L

            opened.file.read(position = 0, target = ByteArray(LENGTH), offset = 0, length = LENGTH) shouldFailWith
                FileError.Failed
            opened.fixture.api.reportedCount = null
            opened.fixture.api.fail("read", NtErrors.ERROR_LOCK_VIOLATION)
            opened.file.read(position = 0, target = ByteArray(LENGTH), offset = 0, length = LENGTH) shouldFailWith
                FileError.Locked
        }
    }

    context("writing") {
        test("writes at a position") {
            val opened = NtOpenedFile(WRITE, TEXT)

            opened.file.write(position = 1, source = "XY".encodeToByteArray(), offset = 0, length = 2).ok() shouldBe 2

            opened.node.content.decodeToString() shouldBe "cXYtent"
        }

        test("appends at the end, whatever the file holds") {
            val opened = NtOpenedFile(APPEND, TEXT)
            val bytes = MORE.encodeToByteArray()

            opened.file.append(source = bytes, offset = 0, length = bytes.size).ok() shouldBe bytes.size

            opened.node.content.decodeToString() shouldBe TEXT + MORE
            opened.fixture.api.requests
                .last()
                .access and NtConstants.FILE_WRITE_DATA shouldBe 0
        }

        test("writes nothing for an empty range and refuses a count beyond it") {
            val opened = NtOpenedFile(WRITE, TEXT)

            opened.file.write(position = 0, source = ByteArray(0), offset = 0, length = 0).ok() shouldBe 0
            opened.fixture.api.reportedCount = LENGTH.toLong()
            opened.file.write(position = 0, source = ByteArray(1), offset = 0, length = 1) shouldFailWith
                FileError.Failed
        }

        test("passes on a failure to write") {
            val opened = NtOpenedFile(READ, TEXT)

            opened.file.append(source = ByteArray(1), offset = 0, length = 1) shouldFailWith FileError.AccessDenied
        }
    }

    context("sizes") {
        test("reports the size and shrinks the file, but never grows it") {
            val opened = NtOpenedFile(WRITE, TEXT)

            opened.file.size().ok() shouldBe TEXT.length.toLong()
            opened.file.truncate(LENGTH.toLong()).ok()
            opened.file.truncate(SHORT).ok()

            opened.node.content.size shouldBe SHORT.toInt()
            opened.fixture.api.truncations shouldContainExactly listOf(SHORT)
        }

        test("passes on a failure to read the size") {
            val opened = NtOpenedFile(WRITE, TEXT)
            opened.fixture.api.fail("stat", NtErrors.ERROR_INVALID_HANDLE)

            opened.file.truncate(SHORT) shouldFailWith FileError.Closed
        }
    }

    context("syncing and describing") {
        test("flushes the file and describes it") {
            val opened = NtOpenedFile(WRITE, TEXT)

            opened.file.sync(isMetadata = true).ok()

            opened.fixture.api.flushes shouldBe 1
            opened.file
                .attributes()
                .ok()
                .type shouldBe FileType.RegularFile
        }
    }

    context("locking") {
        test("takes an exclusive lock, refuses a conflicting one and releases it") {
            val opened = NtOpenedFile(WRITE, TEXT)
            val other = opened.fixture.opened(FILE, WRITE)

            val whole = LENGTH.toLong()

            val lock = opened.file.tryLock(position = 0, size = whole, isShared = false).present()
            other.tryLock(position = 0, size = 1, isShared = true).ok() shouldBe null
            lock.release().ok()

            other.tryLock(position = 0, size = 1, isShared = true).present()
        }

        test("shares a shared lock") {
            val opened = NtOpenedFile(READ, TEXT)
            val other = opened.fixture.opened(FILE, READ)

            opened.file.tryLock(position = 0, size = Long.MAX_VALUE, isShared = true).present()
            other.tryLock(position = 0, size = Long.MAX_VALUE, isShared = true).present()
        }

        test("refuses an exclusive lock on a file not opened for writing") {
            NtOpenedFile(
                READ,
                TEXT,
            ).file.tryLock(position = 0, size = 1, isShared = false) shouldFailWith FileError.AccessDenied
        }

        test("reports a lock held elsewhere or pending as taken") {
            val opened = NtOpenedFile(WRITE, TEXT)
            opened.node.isHeldElsewhere = true

            opened.file.tryLock(position = 0, size = 1, isShared = false).ok() shouldBe null
            opened.node.isHeldElsewhere = false
            opened.fixture.api.fail("lock", NtErrors.ERROR_IO_PENDING)
            opened.file.tryLock(position = 0, size = 1, isShared = false).ok() shouldBe null
        }

        test("passes on another failure to lock and to release") {
            val opened = NtOpenedFile(WRITE, TEXT)
            opened.fixture.api.fail("lock", NtErrors.ERROR_INVALID_HANDLE)

            opened.file.tryLock(position = 0, size = 1, isShared = false) shouldFailWith FileError.Closed
            val lock = opened.file.tryLock(position = 0, size = 1, isShared = false).present()
            lock.release().ok()
            lock.release() shouldFailWith FileError.Failed
        }

        test("never releases through a closed handle") {
            val opened = NtOpenedFile(WRITE, TEXT)
            val lock = opened.file.tryLock(position = 0, size = 1, isShared = false).present()

            opened.file.close()

            lock.release() shouldFailWith FileError.Closed
        }
    }

    context("closing") {
        test("closes the handle exactly once and refuses every call after it") {
            val opened = NtOpenedFile(WRITE, TEXT)
            val bytes = ByteArray(1)

            opened.file.close()
            opened.file.close()

            opened.fixture.api.closes.size shouldBe 1
            val calls: List<Raw<*>> = listOf(
                opened.file.read(position = 0, target = bytes, offset = 0, length = 1),
                opened.file.read(position = 0, target = bytes, offset = 0, length = 0),
                opened.file.write(position = 0, source = bytes, offset = 0, length = 1),
                opened.file.append(source = bytes, offset = 0, length = 0),
                opened.file.size(),
                opened.file.truncate(0),
                opened.file.sync(isMetadata = false),
                opened.file.attributes(),
                opened.file.tryLock(position = 0, size = 1, isShared = true),
            )
            calls.forEach { call -> call shouldFailWith FileError.Closed }
        }
    }
})
