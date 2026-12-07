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

package com.davils.katalog.core.fixture

import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.LockableProvider
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.map
import kotlin.time.Duration

class ThrowingLocks(private val delegate: MemoryProvider = memoryProvider()) : LockableProvider by delegate {
    override suspend fun lock(path: RelativePath, isShared: Boolean, timeout: Duration): ProviderResult<ProviderLock> =
        delegate.lock(path, isShared, timeout).map { lock -> ThrowingLock(lock) }

    private class ThrowingLock(private val lock: ProviderLock) : ProviderLock by lock {
        override suspend fun release() {
            lock.release()
            error(ThrowingProvider.SECRET)
        }
    }
}
