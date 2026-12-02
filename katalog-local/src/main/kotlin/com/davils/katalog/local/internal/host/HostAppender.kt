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
import java.util.concurrent.atomic.AtomicLong

internal class HostAppender(private val file: FileNode, private val onClose: (HostAppender) -> Unit) : Releasable {
    private val closed = AtomicBoolean(false)
    private val known = AtomicLong(file.size().valueOrNull() ?: 0L)

    val size: Long get() = known.get()

    val isClosed: Boolean get() = closed.get()

    fun append(bytes: ByteArray): HostResult<Unit> {
        if (closed.get()) return HostFailure.Closed.failed()
        val appended = appended(ByteBuffer.wrap(bytes))
        if (appended is HostResult.Ok) known.addAndGet(bytes.size.toLong())
        return appended
    }

    fun force(): HostResult<Unit> {
        if (closed.get()) return HostFailure.Closed.failed()
        return file.force()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        file.close()
        onClose(this)
    }

    private fun appended(buffer: ByteBuffer): HostResult<Unit> {
        var step: HostResult<Int> = HostResult.Ok(0)
        while (step is HostResult.Ok && buffer.hasRemaining()) step = file.append(buffer)
        return step.map { }
    }
}
