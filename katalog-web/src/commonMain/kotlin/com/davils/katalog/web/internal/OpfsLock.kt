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

package com.davils.katalog.web.internal

import com.davils.katalog.core.provider.ProviderLock
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard

internal class OpfsLock(override val isShared: Boolean, private val held: HeldLock) : ProviderLock {
    private val lock: Guard = guard()
    private var isReleased: Boolean = false

    override val isHeld: Boolean get() = lock.locked { !isReleased }

    override suspend fun release() {
        val isFirst = lock.locked {
            val isHeldBefore = !isReleased
            isReleased = true
            isHeldBefore
        }
        if (isFirst) held.release()
    }

    override fun toString(): String = "OpfsLock(isShared=$isShared, isHeld=$isHeld)"
}
