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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.binding.NativeHandle
import com.davils.katalog.local.internal.host.FileNode
import com.davils.katalog.local.internal.host.HeldLock
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.host.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import java.nio.ByteBuffer

private const val CHUNK: Int = 1_024 * 1_024
private const val END_OF_FILE: Int = -1
private const val AT_THE_END: Long = -1L

internal class WindowsFile(private val calls: WindowsCalls, private val handle: NativeHandle) : FileNode {
    override fun read(position: Long, target: ByteBuffer): HostResult<Int> {
        val chunk = ByteBuffer.allocateDirect(minOf(a = target.remaining(), b = CHUNK))
        val result = calls.api.read(
            handle = handle.value,
            position = position,
            buffer = chunk,
            length = chunk.capacity(),
        )
        if (!result.isSuccess) return calls.failureOf(result).failed()
        val count = result.value.toInt()
        target.put(chunk.limit(count))
        return HostResult.Ok(END_OF_FILE.takeIf { count == 0 && chunk.capacity() > 0 } ?: count)
    }

    override fun write(position: Long, source: ByteBuffer): HostResult<Int> {
        val chunk = ByteBuffer.allocateDirect(minOf(a = source.remaining(), b = CHUNK))
        val start = source.position()
        chunk.put(source.duplicate().limit(start + chunk.capacity())).flip()
        val result = calls.api.write(
            handle = handle.value,
            position = position,
            buffer = chunk,
            length = chunk.capacity(),
        )
        if (!result.isSuccess) return calls.failureOf(result).failed()
        source.position(start + result.value.toInt())
        return HostResult.Ok(result.value.toInt())
    }

    override fun append(source: ByteBuffer): HostResult<Int> = write(AT_THE_END, source)

    override fun size(): HostResult<Long> = calls.stat(handle).map { stat -> stat.size }

    override fun force(): HostResult<Unit> = calls.unitOf(calls.api.flush(handle.value))

    override fun identity(): NodeIdentity? = calls.identity(handle).valueOrNull()

    override fun tryLock(isShared: Boolean): HostResult<HeldLock?> {
        val result = calls.api.lock(handle.value, isExclusive = !isShared)
        val isHeldElsewhere = !result.isSuccess && result.errorCode == WindowsConstants.ERROR_LOCK_VIOLATION
        if (!result.isSuccess && !isHeldElsewhere) return calls.failureOf(result).failed()
        return HostResult.Ok(HeldLock { calls.unitOf(calls.api.unlock(handle.value)) }.takeIf { result.isSuccess })
    }

    override fun close() {
        handle.close()
    }
}
