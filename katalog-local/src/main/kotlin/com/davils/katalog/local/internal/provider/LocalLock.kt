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

import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.local.internal.host.HostLock
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.log.LocalLog

internal class LocalLock(private val lock: HostLock, private val log: LocalLog) : ProviderLock {
    override val isShared: Boolean = lock.mode == LockMode.Shared

    override val isHeld: Boolean get() = lock.isHeld

    override suspend fun release() {
        val failure = lock.release()
        failure?.let { found -> log.lockReleaseFailed(found) }
    }
}
