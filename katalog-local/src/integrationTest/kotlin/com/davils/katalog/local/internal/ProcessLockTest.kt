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

package com.davils.katalog.local.internal

import com.davils.katalog.local.internal.fixture.ChildJvm
import com.davils.katalog.local.internal.fixture.Disks
import com.davils.katalog.local.internal.fixture.Disks.failure
import com.davils.katalog.local.internal.fixture.Disks.value
import com.davils.katalog.local.internal.fixture.locked
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.LockMode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val NAME: String = "lock"

class ProcessLockTest : FunSpec({
    context("a lock held by another process").config(enabledIf = { Disks.isSecure }) {
        test("excludes this process until that process ends") {
            val root = Disks.temporary("katalog-locks")
            val host = Disks.host(root)

            ChildJvm.start("locked", root, NAME).use { child ->
                child.awaitMarker() shouldBe true

                host.locked(NAME, LockMode.Exclusive, 300.milliseconds).failure() shouldBe HostFailure.Timeout
                host.locked(NAME, LockMode.Shared, 100.milliseconds).failure() shouldBe HostFailure.Timeout
                child.kill()
            }

            val lock = host.locked(NAME, LockMode.Exclusive, 5.seconds).value()
            lock.isHeld shouldBe true
            lock.close()
            host.close()
        }
    }
})
