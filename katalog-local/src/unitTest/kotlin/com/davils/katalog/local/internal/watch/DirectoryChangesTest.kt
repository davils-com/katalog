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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.local.internal.watch

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.watch.fixture.FakeNativeWatchApis
import com.davils.katalog.local.internal.watch.fixture.WatchBuffers
import com.davils.katalog.local.internal.windows.WindowsConstants
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration.Companion.milliseconds

private const val ROOT: String = """\\?\C:\data"""
private const val BUFFER: Int = 4_096
private const val UNKNOWN_ACTION: Int = 9
private const val INVALID_HANDLE: Long = 6
private const val ACCESS_DENIED: Long = 5
private const val NAME_LENGTH: Int = 8
private const val MODIFIED: Int = 3

private fun buffer(): ByteBuffer = ByteBuffer.allocateDirect(BUFFER).order(ByteOrder.LITTLE_ENDIAN)

class DirectoryChangesTest : FunSpec({
    context("change records") {
        test("are decoded in order with their actions") {
            val target = buffer()
            val length = WatchBuffers.notifications(
                target,
                listOf(1 to """docs\a.txt""", 2 to "b", 3 to "c", 4 to "d", 5 to "e"),
            )

            DirectoryChangesWatcher.decode(target, length) shouldBe listOf(
                WatchHint(WatchKind.Created, listOf("docs", "a.txt")),
                WatchHint(WatchKind.Removed, listOf("b")),
                WatchHint(WatchKind.Modified, listOf("c")),
                WatchHint(WatchKind.RenamedFrom, listOf("d")),
                WatchHint(WatchKind.RenamedTo, listOf("e")),
            )
        }

        test("skip invalid names, report unknown actions and malformed records as an overflow") {
            val target = buffer()
            val length = WatchBuffers.notifications(
                target,
                listOf(1 to "CON", 1 to ReservedNames.staging("x"), 1 to "", UNKNOWN_ACTION to "x"),
            )

            DirectoryChangesWatcher.decode(target, length) shouldBe listOf(WatchHint(WatchKind.Overflow, listOf("x")))
            DirectoryChangesWatcher.decode(target, 0).shouldBeEmpty()
            DirectoryChangesWatcher.decode(
                target,
                DirectoryChangeRecords.HEADER - 1,
            ) shouldBe listOf(WatchHint(WatchKind.Overflow, emptyList()))
            target.putInt(NAME_LENGTH, 1)
            DirectoryChangeRecords.read(target, length) shouldBe null
            target.putInt(NAME_LENGTH, -Char.SIZE_BYTES)
            DirectoryChangeRecords.read(target, length) shouldBe null
            target.putInt(NAME_LENGTH, BUFFER)
            DirectoryChangeRecords.read(target, length) shouldBe null
            target.putInt(NAME_LENGTH, 2)
            target.putInt(0, 2)
            DirectoryChangeRecords.read(target, length) shouldBe null
            target.putInt(0, DirectoryChangeRecords.HEADER + 1)
            DirectoryChangeRecords.read(target, length) shouldBe null
        }
    }

    context("the watcher of ReadDirectoryChangesW") {
        test("opens the root, polls hints and an overflow and closes once") {
            val api = FakeNativeWatchApis()
            api.reads.addLast { target ->
                val length = WatchBuffers.notifications(target, listOf(MODIFIED to "x"))
                NativeResult.success(length.toLong())
            }
            api.reads.addLast { NativeResult.failure(WindowsConstants.ERROR_NOTIFY_ENUM_DIR) }
            val watcher = DirectoryChangesWatcher.start(api, ROOT).value()

            watcher.coverage shouldBe WatchCoverage.Full
            watcher.poll(10.milliseconds).value() shouldBe listOf(WatchHint(WatchKind.Modified, listOf("x")))
            watcher.poll(10.milliseconds).value() shouldBe listOf(WatchHint(WatchKind.Overflow, emptyList()))
            watcher.poll(10.milliseconds).value() shouldBe emptyList()
            watcher.close()
            watcher.close()

            api.opened shouldBe listOf(ROOT)
            api.cancelled.size shouldBe 1
            api.closed.size shouldBe 1
        }

        test("maps a cancelled or closed watch and other failures") {
            val api = FakeNativeWatchApis()
            listOf(WindowsConstants.ERROR_OPERATION_ABORTED, INVALID_HANDLE, ACCESS_DENIED).forEach { code ->
                api.reads.addLast { NativeResult.failure(code) }
            }
            val watcher = DirectoryChangesWatcher.start(api, ROOT).value()

            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Closed
            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Closed
            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Io
        }

        test("is unsupported when the directory cannot be opened") {
            val api = FakeNativeWatchApis()
            api.openResult = NativeResult.failure(ACCESS_DENIED)

            DirectoryChangesWatcher.start(api, ROOT).failure() shouldBe HostFailure.Unsupported
        }
    }
})
