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

import java.util.concurrent.atomic.AtomicBoolean

internal class HostLock(val mode: LockMode, private val unlock: () -> HostFailure?) : Releasable {
    private val released = AtomicBoolean(false)

    val isHeld: Boolean get() = !released.get()

    fun release(): HostFailure? {
        if (!released.compareAndSet(false, true)) return null
        return unlock()
    }

    override fun close() {
        release()
    }
}
