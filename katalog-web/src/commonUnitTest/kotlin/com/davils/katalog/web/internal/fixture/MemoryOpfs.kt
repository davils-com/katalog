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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.web.internal.BrowserFailure
import com.davils.katalog.web.internal.BrowserResult
import com.davils.katalog.web.internal.OpfsBackend
import com.davils.katalog.web.internal.OpfsDirectory
import com.davils.katalog.web.internal.StorageEstimate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class MemoryOpfs : OpfsBackend {
    private val mutex: Mutex = Mutex()
    val origin: MemoryOpfsNode.Directory = MemoryOpfsNode.Directory(isRoot = true)
    var isMoveSupported: Boolean = true
    var isWritableSupported: Boolean = true
    var quota: Long = Long.MAX_VALUE
    var isPersistent: Boolean = false
    private var clock: Long = 0

    override suspend fun root(): BrowserResult<OpfsDirectory> = BrowserResult.Ok(MemoryOpfsDirectory(this, origin))

    override suspend fun estimate(): BrowserResult<StorageEstimate> =
        locked { BrowserResult.Ok(StorageEstimate(usage = origin.bytes(), quota = quota)) }

    override suspend fun persist(): BrowserResult<Boolean> {
        isPersistent = true
        return BrowserResult.Ok(true)
    }

    override suspend fun isPersisted(): BrowserResult<Boolean> = BrowserResult.Ok(isPersistent)

    suspend fun <T> locked(block: () -> T): T = mutex.withLock { block() }

    fun tick(): Long {
        clock += 1
        return clock
    }

    internal companion object {
        val NOT_FOUND: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.NotFound)
        val TYPE_MISMATCH: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.TypeMismatch)
        val INVALID_NAME: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.InvalidName)
        val NOT_EMPTY: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.InvalidModification)
        val INVALID_STATE: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.InvalidState)
        val QUOTA: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.QuotaExceeded)
    }
}
