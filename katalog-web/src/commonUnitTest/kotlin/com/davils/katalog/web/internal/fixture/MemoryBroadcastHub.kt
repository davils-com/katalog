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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.web.internal.BroadcastBackend
import com.davils.katalog.web.internal.BroadcastPort
import com.davils.katalog.web.internal.BrowserResult
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard

internal class MemoryBroadcastHub : BroadcastBackend {
    private val lock: Guard = guard()
    private val ports: MutableList<MemoryBroadcastPort> = mutableListOf()
    val posted: MutableList<String> = mutableListOf()
    var isRefusingListeners: Boolean = false

    val openPorts: Int get() = lock.locked { ports.size }

    override fun open(name: String): BrowserResult<BroadcastPort> {
        val port = MemoryBroadcastPort(hub = this, name = name)
        port.isRefusingListeners = isRefusingListeners
        lock.locked { ports += port }
        return BrowserResult.Ok(port)
    }

    fun deliver(from: MemoryBroadcastPort, message: String) {
        val receivers = lock.locked {
            posted += message
            ports.filter { port -> port !== from && port.name == from.name }
        }
        receivers.forEach { port -> port.receive(message) }
    }

    fun unregister(port: MemoryBroadcastPort) {
        lock.locked { ports -= port }
    }
}
