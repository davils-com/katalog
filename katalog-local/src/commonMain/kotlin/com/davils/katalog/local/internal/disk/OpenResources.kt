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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard

internal class OpenResources(private val limit: Int) {
    private val guard = guard()
    private val open = LinkedHashSet<AutoCloseable>()
    private var isClosed = false

    val size: Int get() = guard.locked { open.size }

    fun <T : AutoCloseable> registered(resource: T): T {
        val refusal = guard.locked { refusalOf(resource) }
        if (refusal != null) resource.close()
        if (refusal != null) throw Refused(refusal)
        return resource
    }

    fun remove(resource: AutoCloseable) {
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

    private fun refusalOf(resource: AutoCloseable): FileFailure? {
        val refusal = ProviderFailures.closed.takeIf { isClosed }
            ?: FileFailure.Overloaded.takeIf { open.size >= limit }
        if (refusal == null) open.add(resource)
        return refusal
    }
}
