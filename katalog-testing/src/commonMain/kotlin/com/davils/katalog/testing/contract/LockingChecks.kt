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

package com.davils.katalog.testing.contract

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.LockableProvider
import com.davils.katalog.testing.ProviderCheck
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.yield
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val GROUP: String = "locking"
private const val LOCKING: String = "the lock"
private val WAIT = 5.seconds

internal class LockingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "refuses a second exclusive lock while one is held") {
            subject.useAs<LockableProvider> { provider ->
                val first = Expect.success(provider.lock(Seed.A, isShared = false, timeout = Duration.ZERO), LOCKING)
                Expect.equal(first.isHeld, expected = true, what = "whether the first lock is held")
                Expect.equal(first.isShared, expected = false, what = "whether the first lock is shared")
                Expect.failure(
                    provider.lock(Seed.A, isShared = false, timeout = Duration.ZERO),
                    FileFailure.Locked,
                    LOCKING,
                )
                first.release()
                Expect.isTrue(!first.isHeld, "a released lock is not held")
            }
        },
        ProviderCheck(group = GROUP, name = "admits a lock again after a release and releases twice without harm") {
            subject.useAs<LockableProvider> { provider ->
                repeat(2) {
                    val lock = Expect.success(provider.lock(Seed.A, isShared = false, timeout = Duration.ZERO), LOCKING)
                    lock.release()
                    lock.release()
                }
            }
        },
        ProviderCheck(group = GROUP, name = "admits several shared locks but no exclusive one beside them") {
            subject.useAs<LockableProvider> { provider ->
                val first = Expect.success(provider.lock(Seed.A, isShared = true, timeout = Duration.ZERO), LOCKING)
                val second = Expect.success(provider.lock(Seed.A, isShared = true, timeout = Duration.ZERO), LOCKING)
                Expect.failure(
                    provider.lock(Seed.A, isShared = false, timeout = Duration.ZERO),
                    FileFailure.Locked,
                    LOCKING,
                )
                first.release()
                second.release()
            }
        },
        ProviderCheck(group = GROUP, name = "waits for a release within its timeout") {
            subject.useAs<LockableProvider> { provider ->
                val first = Expect.success(provider.lock(Seed.A, isShared = false, timeout = Duration.ZERO), LOCKING)
                coroutineScope {
                    val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                        provider.lock(Seed.A, isShared = false, timeout = WAIT)
                    }
                    yield()
                    first.release()
                    Expect.success(waiting.await(), LOCKING).release()
                }
            }
        },
        ProviderCheck(group = GROUP, name = "reports not found when locking a missing path") {
            subject.useAs<LockableProvider> { provider ->
                Expect.failure(
                    provider.lock(Seed.MISSING, isShared = false, timeout = Duration.ZERO),
                    FileFailure.NotFound,
                    LOCKING,
                )
            }
        },
    )
}
