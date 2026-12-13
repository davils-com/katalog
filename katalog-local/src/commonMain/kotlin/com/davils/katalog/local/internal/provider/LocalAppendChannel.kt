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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.FileChannel
import com.davils.katalog.files.FileException
import com.davils.katalog.local.internal.disk.ProviderFailures
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign

internal class LocalAppendChannel(
    private val channel: FileChannel,
    opened: Long,
    private val closed: (AutoCloseable) -> Unit,
) : AppendChannel {
    private val written = AtomicLong(opened)

    override val size: Long get() = written.load()

    override val isClosed: Boolean get() = !channel.isOpen

    override suspend fun append(bytes: ByteString): ProviderResult<Unit> = attempted(bytes.size) {
        appended(bytes.toByteArray(), offset = 0)
        written += bytes.size.toLong()
    }

    override suspend fun flush(): ProviderResult<Unit> = attempted(length = 0) { channel.sync() }

    override suspend fun close(): ProviderResult<Unit> {
        if (isClosed) return ProviderResult.Success(Unit)
        val synced = attempted(length = 0) { channel.sync() }
        shut()
        return synced
    }

    override fun toString(): String = "LocalAppendChannel(size=$size, isClosed=$isClosed)"

    private tailrec suspend fun appended(bytes: ByteArray, offset: Int) {
        if (offset >= bytes.size) return
        val count = channel.write(at = 0L, from = bytes, offset = offset, length = bytes.size - offset)
        appended(bytes, offset = offset + count)
    }

    private fun shut() {
        channel.close()
        closed(channel)
    }

    private suspend fun attempted(length: Int, block: suspend () -> Unit): ProviderResult<Unit> {
        if (isClosed) return ProviderFailures.failed(ProviderFailures.closed)
        return try {
            block()
            ProviderResult.Success(Unit)
        } catch (failure: FileException) {
            val written = size
            val refusal = ProviderFailures.full(
                error = failure.error,
                operation = FileOperation.Write,
                attempted = written + length,
                written = written,
            )
            ProviderFailures.failed(refusal)
        }
    }
}
