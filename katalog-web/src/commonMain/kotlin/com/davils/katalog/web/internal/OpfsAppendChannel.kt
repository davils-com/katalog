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

package com.davils.katalog.web.internal

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.bytestring.ByteString

private const val CLOSED: String = "the channel was closed"

internal class OpfsAppendChannel(
    private val file: OpfsFile,
    private val commits: OpfsCommits,
    opened: Long,
    private val isOpen: () -> Boolean,
) : AppendChannel {
    private val mutex: Mutex = Mutex()
    private val pending: MutableList<ByteArray> = mutableListOf()
    private var known: Long = opened
    private var isShut: Boolean = false

    override val size: Long get() = known

    override val isClosed: Boolean get() = isShut

    override suspend fun append(bytes: ByteString): ProviderResult<Unit> = mutex.withLock {
        refusal() ?: kept(bytes)
    }

    override suspend fun flush(): ProviderResult<Unit> = mutex.withLock {
        refusal() ?: committed()
    }

    override suspend fun close(): ProviderResult<Unit> = mutex.withLock {
        val flushed = when (isShut || !isOpen()) {
            true -> ProviderResult.Success(Unit)
            false -> committed()
        }
        isShut = true
        pending.clear()
        flushed
    }

    override fun toString(): String = "OpfsAppendChannel(size=$size, isClosed=$isClosed)"

    private fun refusal(): ProviderResult.Failure? {
        val failure = FileFailure.Unavailable(CLOSED).takeIf { isShut } ?: OpfsFailures.closed.takeUnless { isOpen() }
        return failure?.let { found -> ProviderResult.Failure(found) }
    }

    private fun kept(bytes: ByteString): ProviderResult<Unit> {
        pending += bytes.toByteArray()
        known += bytes.size
        return ProviderResult.Success(Unit)
    }

    private suspend fun committed(): ProviderResult<Unit> {
        val bytes = pending.fold(ByteArray(0)) { all, part -> all + part }
        val written = commits.appended(file, bytes, FileOperation.Write)
        if (written is ProviderResult.Success) pending.clear()
        return written
    }
}
