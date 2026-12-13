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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.local.internal.fixture.ChildJvm
import com.davils.katalog.local.internal.fixture.Disks
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val NAME: String = "lock"

private val path: RelativePath = RelativePath.parse(NAME)

class ProcessLockTest : FunSpec({
    context("a lock held by another process") {
        test("excludes this process until that process ends") {
            val root = Disks.temporary("katalog-locks")
            val provider = Disks.provider(root)

            ChildJvm.start("locked", root, NAME).use { child ->
                withClue({ child.output() }) { child.awaitMarker() shouldBe true }

                provider.lock(path, isShared = false, timeout = 300.milliseconds) shouldBe
                    ProviderResult.Failure(FileFailure.Locked)
                provider.lock(path, isShared = true, timeout = 100.milliseconds) shouldBe
                    ProviderResult.Failure(FileFailure.Locked)
                child.kill()
            }

            val lock = provider.lock(path, isShared = false, timeout = 5.seconds)
            val held = lock.shouldBeInstanceOf<ProviderResult.Success<ProviderLock>>().value
            held.isHeld shouldBe true
            held.release()
            provider.close()
        }
    }
})
