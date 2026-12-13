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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.write
import com.davils.katalog.local.LocalProviderBuilder
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.RecordingLogger
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.hostPath
import com.davils.katalog.local.fixture.loggingTo
import com.davils.katalog.local.fixture.scratch
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.internal.disk.Session
import com.davils.katalog.local.internal.disk.Staging
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.kore.core.identity.generator.UuidV7Generator
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class LocalLocksTest : FunSpec({
    context("the locks of a provider") {
        test("are refused beyond their limit and all released on close") {
            scratch { root ->
                root.file(NOTES).write(HELLO)
                val builder = LocalProviderBuilder()
                builder.root = root.hostPath
                val configuration = builder.build()
                val staging = Staging(uuids = UuidV7Generator, clock = Clock.System, grace = 1.hours)
                val log = LocalLog(loggingTo(RecordingLogger()))
                val session = Session(
                    rootPath = root.hostPath,
                    configuration = configuration,
                    platform = LocalPlatform.current,
                    staging = staging,
                    log = log,
                )
                val locks = LocalLocks(log, limit = 1)
                val lock: suspend () -> ProviderResult<ProviderLock> = {
                    session.within(FileOperation.Lock) { resolver ->
                        locks.locked(resolver = resolver, names = listOf(NOTES), isShared = true, timeout = 1.seconds)
                    }
                }

                val first = lock().valueOf()
                lock().failureOf() shouldBe FileFailure.Overloaded
                locks.closeAll()

                first.isHeld shouldBe false
                session.close() shouldBe true
            }
        }
    }
})
