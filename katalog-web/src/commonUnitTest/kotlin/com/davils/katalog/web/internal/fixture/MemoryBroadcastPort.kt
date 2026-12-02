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

import com.davils.katalog.web.internal.BroadcastPort
import com.davils.katalog.web.internal.BrowserFailure

internal class MemoryBroadcastPort(private val hub: MemoryBroadcastHub, val name: String) : BroadcastPort {
    private var listener: ((String) -> Unit)? = null
    var isRefusingListeners: Boolean = false

    override fun post(message: String): BrowserFailure? {
        hub.deliver(from = this, message = message)
        return null
    }

    override fun listen(maxLength: Int, listener: (String) -> Unit): Boolean {
        this.listener = { message -> if (message.length <= maxLength) listener(message) }
        return !isRefusingListeners
    }

    fun receive(message: String) {
        listener?.invoke(message)
    }

    override fun close() {
        hub.unregister(this)
    }
}
