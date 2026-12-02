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

package com.davils.katalog.local.internal.host

import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.host.fixture.DiskCall
import com.davils.katalog.local.internal.host.fixture.LOCK
import com.davils.katalog.local.internal.host.fixture.LockFixture
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.value
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val OTHER: String = "other"
private const val OPEN_WITH_SPARE: Int = 3

class LocksTest : FunSpec({
    coroutineTestScope = true

    context("an exclusive lock") {
        test("excludes a second lock until it is released") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val first = locks.lock().value()
            val started = testCoroutineScheduler.timeSource.markNow()

            locks.lock(timeout = 200.milliseconds).failure() shouldBe HostFailure.Timeout

            started.elapsedNow() shouldBe 200.milliseconds
            locks.file.isExclusive shouldBe true
            first.close()
            first.close()
            first.isHeld shouldBe false
            locks.file.isExclusive shouldBe false
            locks.lock().value().mode shouldBe LockMode.Exclusive
        }

        test("waits for a lock that is released while it polls") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val first = locks.lock().value()

            val second = async { locks.lock(timeout = 1.seconds) }
            launch {
                delay(100.milliseconds)
                first.close()
            }

            second.await().value().isHeld shouldBe true
        }

        test("waits for another process and gives up at the deadline") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.file.isExclusive = true

            locks.lock(timeout = 50.milliseconds).failure() shouldBe HostFailure.Timeout
            locks.disk.openHandles shouldBe 1
        }
    }

    context("shared locks") {
        test("share one lock of the operating system and exclude an exclusive one") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val first = locks.lock(LockMode.Shared).value()
            val second = locks.lock(LockMode.Shared).value()

            locks.file.sharedHolders shouldBe 1
            locks.table.size shouldBe 1
            locks.lock(timeout = Duration.ZERO).failure() shouldBe HostFailure.Timeout
            first.close()
            locks.file.sharedHolders shouldBe 1
            second.close()
            locks.file.sharedHolders shouldBe 0
            locks.table.size shouldBe 0
        }
    }

    context("acquiring") {
        test("creates a missing file for the owner only when asked to") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)

            locks.lock(name = "missing").failure() shouldBe HostFailure.NotFound
            locks.lock(name = "made", creates = true).value()

            locks.root.children
                .getValue("made")
                .permissions shouldBe HostPermission.ownerOnlyFile
        }

        test("takes the file that another creator made first") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.disk.before(DiskCall.OpenFile) { name ->
                if (name == "raced" && name !in locks.root.children) locks.disk.file(locks.root, name)
            }

            locks.lock(name = "raced", creates = true).value().isHeld shouldBe true
        }

        test("reports a file that cannot be created") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.disk.fail(DiskCall.OpenFile, HostFailure.AccessDenied)

            locks.lock(name = "made", creates = true).failure() shouldBe HostFailure.AccessDenied
        }

        test("refuses what is no file and a file without an identity") {
            val locks = LockFixture(testCoroutineScheduler.timeSource, SymbolicLinkPolicy.DoNotFollow)
            locks.disk.directory(locks.root, "directory")
            locks.disk.link(locks.root, "link", target = LOCK)
            locks.disk.device(locks.root, "device")
            locks.disk.file(locks.root, "anonymous").hasIdentity = false

            locks.lock(name = "directory").failure() shouldBe HostFailure.IsDirectory
            locks.lock(name = "link").failure() shouldBe HostFailure.WrongKind
            locks.lock(name = "device").failure() shouldBe HostFailure.WrongKind
            locks.lock(name = "anonymous").failure() shouldBe HostFailure.Unsupported
            val unnamed = locks.host.lock(
                path = emptyList(),
                mode = LockMode.Shared,
                timeout = Duration.ZERO,
                creates = false,
            )
            unnamed.failure() shouldBe HostFailure.Confinement
        }

        test("reports a failed open and a failed lock of the operating system") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)

            locks.disk.fail(call = DiskCall.Attributes, failure = HostFailure.Io, name = LOCK, times = 2)
            locks.lock().failure() shouldBe HostFailure.Io

            locks.disk.fail(DiskCall.OpenFile, HostFailure.Io)
            locks.lock().failure() shouldBe HostFailure.Io
            locks.disk.fail(DiskCall.TryLock, HostFailure.Io)
            locks.lock().failure() shouldBe HostFailure.Io
            locks.disk.openHandles shouldBe 1
        }

        test("retries when the file was swapped while it was opened") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.disk.isIdentifyingFiles = true
            val opened = mutableListOf<String>()
            locks.disk.before(DiskCall.OpenFile) { name ->
                if (opened.isEmpty()) locks.disk.file(locks.root, LOCK)
                opened += name
            }

            locks.lock().value().isHeld shouldBe true
            locks.disk.openHandles shouldBe 2
        }

        test("keeps a channel of a locked file that was swapped in until the table closes") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val other = locks.disk.file(locks.root, OTHER)
            locks.lock().value()
            locks.disk.before(
                DiskCall.OpenFile,
            ) { name -> if (name == OTHER) locks.root.children[OTHER] = locks.file }

            locks.lock(name = OTHER, timeout = 20.milliseconds).failure() shouldBe HostFailure.Timeout
            other.isExclusive shouldBe false
            locks.disk.openHandles shouldBe OPEN_WITH_SPARE

            locks.table.close()
            locks.disk.openHandles shouldBe 1
            locks.lock().failure() shouldBe HostFailure.Closed
        }

        test("waits while the same file is being locked by another caller") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.disk.before(DiskCall.TryLock) {
                runBlocking { locks.lock(timeout = Duration.ZERO).failure() shouldBe HostFailure.Timeout }
            }

            locks.lock().value().isHeld shouldBe true
        }

        test("retries when the identity of the opened file cannot be read") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val opened = mutableListOf<String>()
            locks.disk.before(DiskCall.OpenFile) { name ->
                if (opened.isEmpty()) locks.disk.fail(DiskCall.Attributes, HostFailure.Io, name = LOCK)
                opened += name
            }

            locks.lock().value().isHeld shouldBe true
            locks.disk.openHandles shouldBe 2
        }

        test("keeps no more swapped channels than the limit") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.lock().value()
            locks.disk.before(DiskCall.OpenFile) { name -> locks.root.children[name] = locks.file }

            repeat(LocalLimits.MAX_LOCKS + 1) { index ->
                locks.disk.file(locks.root, "swap$index")
                locks.lock(name = "swap$index", timeout = Duration.ZERO).failure() shouldBe HostFailure.Timeout
            }

            locks.disk.openHandles shouldBe LocalLimits.MAX_LOCKS + 2
        }

        test("releases a lock once even after the table closed") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val held = locks.lock().value()

            locks.table.close()
            held.close()

            locks.file.isExclusive shouldBe false
            locks.disk.openHandles shouldBe 1
        }

        test("releases a lock taken while the table closed") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            locks.disk.before(DiskCall.TryLock) { locks.table.close() }

            locks.lock().failure() shouldBe HostFailure.Closed

            locks.file.isExclusive shouldBe false
            locks.disk.openHandles shouldBe 1
        }

        test("refuses more locked files than the limit") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            repeat(LocalLimits.MAX_LOCKS) { index ->
                locks.disk.file(locks.root, "file$index")
                locks.lock(name = "file$index").value()
            }

            locks.lock().failure() shouldBe HostFailure.Limit
        }
    }

    context("closing the host") {
        test("releases every lock it took") {
            val locks = LockFixture(testCoroutineScheduler.timeSource)
            val held = locks.lock().value()

            locks.host.close()

            held.isHeld shouldBe false
            locks.file.isExclusive shouldBe false
            locks.lock().failure() shouldBe HostFailure.Closed
        }
    }
})
