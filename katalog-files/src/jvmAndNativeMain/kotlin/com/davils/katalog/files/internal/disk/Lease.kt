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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard

internal class Lease<T : Any>(private val handle: T, private val closer: (T) -> Unit) {
    private val lock = guard()
    private var users: Int = 0
    private var isClosing: Boolean = false
    private var isReleased: Boolean = false

    val isOpen: Boolean get() = lock.locked { !isClosing }

    inline fun <R> leased(action: (T) -> Raw<R>): Raw<R> {
        val held = acquire() ?: return FileError.Closed.failed()
        return try {
            action(held)
        } finally {
            release()
        }
    }

    fun close() {
        val isClosingNow = lock.locked {
            isClosing = true
            val isIdle = users == 0 && !isReleased
            if (isIdle) isReleased = true
            isIdle
        }
        if (isClosingNow) closer(handle)
    }

    @PublishedApi
    internal fun acquire(): T? = lock.locked {
        handle.takeUnless { isClosing }?.also { users++ }
    }

    @PublishedApi
    internal fun release() {
        val isLast = lock.locked {
            users--
            val isFinal = isClosing && users == 0 && !isReleased
            if (isFinal) isReleased = true
            isFinal
        }
        if (isLast) closer(handle)
    }
}
