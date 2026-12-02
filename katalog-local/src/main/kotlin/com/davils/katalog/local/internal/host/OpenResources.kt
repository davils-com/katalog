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

package com.davils.katalog.local.internal.host

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard

internal class OpenResources(private val limit: Int) {
    private val guard = guard()
    private val open = LinkedHashSet<Releasable>()
    private var isClosed = false

    val size: Int get() = guard.locked { open.size }

    fun add(resource: Releasable): Boolean = guard.locked {
        val isAccepted = !isClosed && open.size < limit
        if (isAccepted) open.add(resource)
        isAccepted
    }

    fun <T : Releasable> registered(resource: T): HostResult<T> {
        if (add(resource)) return HostResult.Ok(resource)
        resource.close()
        return HostFailure.Limit.failed()
    }

    fun remove(resource: Releasable) {
        guard.locked { open.remove(resource) }
    }

    fun closeAll() {
        val closing = guard.locked {
            isClosed = true
            val all = open.toList()
            open.clear()
            all
        }
        closing.forEach { resource -> resource.close() }
    }
}
