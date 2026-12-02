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
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.watch.fixture.FakeNativeWatchApis
import com.davils.katalog.local.internal.watch.fixture.WatchBuffers
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration.Companion.milliseconds

private const val ROOT: String = "/Users/ada/data"
private const val REAL_ROOT: String = "/private/Users/ada/data"
private const val ECANCELED: Long = 89
private const val EBADF: Long = 9
private const val EIO: Long = 5
private const val BUFFER: Int = 4_096
private const val EVENT: Long = 7

private fun buffer(): ByteBuffer = ByteBuffer.allocateDirect(BUFFER).order(ByteOrder.LITTLE_ENDIAN)

private fun decoded(vararg records: Triple<Int, Long, String>, exists: Boolean = true): List<WatchHint> {
    val target = buffer()
    val length = WatchBuffers.fsEvents(target, records.toList())
    return FsEventsDecoder(listOf(ROOT, "$REAL_ROOT/")) { exists }.decode(target, length)
}

private fun started(api: FakeNativeWatchApis, root: String, prefixes: List<String>): HostResult<FsEventsWatcher> =
    FsEventsWatcher.start(api = api, root = root, decoder = FsEventsDecoder(prefixes) { true }, latencyMillis = 0)

private const val DOCS: String = "docs"
private const val A_TXT: String = "a.txt"
private val docsFile: List<String> = listOf(DOCS, A_TXT)

private const val ROOT_X: String = "$ROOT/x"

class FsEventsTest : FunSpec({
    context("FSEvents records") {
        test("are read in order and aligned to eight bytes") {
            val target = buffer()
            val length = WatchBuffers.fsEvents(
                target,
                listOf(Triple(1, EVENT, "/a"), Triple(2, EVENT + 1, "/bcdefghi")),
            )

            FsEventsRecords.read(
                target,
                length,
            ) shouldBe listOf(FsEventsRecord(1, EVENT, "/a"), FsEventsRecord(2, EVENT + 1, "/bcdefghi"))
            FsEventsRecords.aligned(
                FsEventsRecords.HEADER + 1,
            ) shouldBe FsEventsRecords.HEADER + FsEventsRecords.ALIGNMENT
        }

        test("are refused when a record leaves the buffer or has a negative length") {
            val target = buffer()
            val length = WatchBuffers.fsEvents(target, listOf(Triple(1, EVENT, "/abc")))

            FsEventsRecords.read(target, length - FsEventsRecords.ALIGNMENT) shouldBe null
            FsEventsRecords.read(target, FsEventsRecords.HEADER - 1) shouldBe null
            target.putInt(Int.SIZE_BYTES, -1)
            FsEventsRecords.read(target, length) shouldBe null
            FsEventsRecords.read(target, 0) shouldBe emptyList()
        }
    }

    context("decoding events") {
        test("gives a hint for every flag of an item with its kind") {
            val flags = FsEventsFlags.ITEM_CREATED or FsEventsFlags.ITEM_MODIFIED or FsEventsFlags.ITEM_XATTR_MOD or
                FsEventsFlags.ITEM_IS_FILE or FsEventsFlags.ITEM_REMOVED

            decoded(Triple(flags, EVENT, "$ROOT/$DOCS/$A_TXT")) shouldBe listOf(
                WatchHint(WatchKind.Created, docsFile, isDirectory = false),
                WatchHint(WatchKind.Removed, docsFile, isDirectory = false),
                WatchHint(WatchKind.Modified, docsFile, isDirectory = false),
                WatchHint(WatchKind.Attributes, docsFile, isDirectory = false),
            )
            decoded(Triple(FsEventsFlags.ITEM_CREATED or FsEventsFlags.ITEM_IS_DIR, EVENT, "$REAL_ROOT/docs")) shouldBe
                listOf(WatchHint(WatchKind.Created, listOf("docs"), isDirectory = true))
            decoded(Triple(FsEventsFlags.ITEM_MODIFIED, EVENT, ROOT_X)) shouldBe
                listOf(WatchHint(WatchKind.Modified, listOf("x"), isDirectory = null))
        }

        test("tells the two sides of a rename apart by what exists") {
            decoded(Triple(FsEventsFlags.ITEM_RENAMED, EVENT, ROOT_X), exists = true) shouldBe
                listOf(WatchHint(WatchKind.RenamedTo, listOf("x")))
            decoded(Triple(FsEventsFlags.ITEM_RENAMED, EVENT, ROOT_X), exists = false) shouldBe
                listOf(WatchHint(WatchKind.RenamedFrom, listOf("x")))
        }

        test("reports dropped events, a changed root and paths outside the root") {
            decoded(
                Triple(FsEventsFlags.USER_DROPPED, EVENT, "$ROOT/docs"),
            ) shouldBe listOf(WatchHint(WatchKind.Overflow, listOf("docs")))
            decoded(
                Triple(FsEventsFlags.ROOT_CHANGED, EVENT, ROOT),
            ) shouldBe listOf(WatchHint(WatchKind.RootChanged, emptyList()))
            decoded(
                Triple(FsEventsFlags.ITEM_CREATED, EVENT, "/elsewhere"),
            ) shouldBe listOf(WatchHint(WatchKind.Overflow, emptyList()))
            decoded(Triple(FsEventsFlags.ITEM_CREATED, EVENT, ROOT)).shouldBeEmpty()
            decoded(Triple(FsEventsFlags.ITEM_CREATED, EVENT, "$ROOT/${ReservedNames.staging("x")}")).shouldBeEmpty()
        }

        test("reports an overflow for records that are malformed") {
            val target = buffer()
            target.putInt(Int.SIZE_BYTES, BUFFER)

            FsEventsDecoder(listOf(ROOT)) { true }.decode(target, FsEventsRecords.HEADER) shouldBe
                listOf(WatchHint(WatchKind.Overflow, emptyList()))
        }
    }

    context("the FSEvents watcher") {
        test("opens a stream on the real root, polls hints and closes once") {
            val api = FakeNativeWatchApis()
            api.reads.addLast { target ->
                val length = WatchBuffers.fsEvents(
                    target,
                    listOf(Triple(FsEventsFlags.ITEM_MODIFIED, EVENT, "$REAL_ROOT/x")),
                )
                NativeResult.success(length.toLong())
            }
            val watcher = started(api, REAL_ROOT, listOf(REAL_ROOT)).value()

            watcher.coverage shouldBe WatchCoverage.Full
            watcher.poll(10.milliseconds).value() shouldBe listOf(WatchHint(WatchKind.Modified, listOf("x")))
            watcher.poll(10.milliseconds).value() shouldBe emptyList()
            watcher.close()
            watcher.close()

            api.opened shouldBe listOf(REAL_ROOT)
            api.cancelled.size shouldBe 1
            api.closed.size shouldBe 1
        }

        test("maps a cancelled or closed stream and other failures") {
            val api = FakeNativeWatchApis()
            listOf(ECANCELED, EBADF, EIO).forEach { code -> api.reads.addLast { NativeResult.failure(code) } }
            val watcher = started(api, "", emptyList()).value()

            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Closed
            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Closed
            watcher.poll(10.milliseconds).failure() shouldBe HostFailure.Io
        }

        test("is unsupported when the stream cannot be opened") {
            val api = FakeNativeWatchApis()
            api.openResult = NativeResult.failure(EIO)

            started(api, ROOT, listOf(ROOT)).failure() shouldBe HostFailure.Unsupported
        }
    }

    context("native timeouts") {
        test("are clamped to the range of an int") {
            NativeTimeouts.millisOf((-1).milliseconds) shouldBe 0
            NativeTimeouts.millisOf(LocalLimits.WATCH_BUFFER_BYTES.milliseconds) shouldBe LocalLimits.WATCH_BUFFER_BYTES
            NativeTimeouts.millisOf(Long.MAX_VALUE.milliseconds) shouldBe Int.MAX_VALUE
        }
    }
})
