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

import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

internal class HostReader(private val file: FileNode, private val onClose: (HostReader) -> Unit) : Releasable {
    private val closed = AtomicBoolean(false)

    fun read(position: Long, target: ByteBuffer): HostResult<Int> {
        if (closed.get()) return HostFailure.Closed.failed()
        return file.read(position, target)
    }

    fun size(): HostResult<Long> {
        if (closed.get()) return HostFailure.Closed.failed()
        return file.size()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        file.close()
        onClose(this)
    }
}
