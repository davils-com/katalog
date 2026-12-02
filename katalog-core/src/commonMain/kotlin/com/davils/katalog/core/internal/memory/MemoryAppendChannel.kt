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

package com.davils.katalog.core.internal.memory

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.map
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val CLOSED: String = "the channel was closed"

internal class MemoryAppendChannel(private val store: MemoryStore, private val path: RelativePath, opened: Long) :
    AppendChannel {
    private val known: AtomicLong = AtomicLong(opened)
    private val closed: AtomicBoolean = AtomicBoolean(false)

    override val size: Long get() = known.load()

    override val isClosed: Boolean get() = closed.load()

    override suspend fun append(bytes: ByteString): ProviderResult<Unit> {
        if (closed.load()) return ProviderResult.Failure(FileFailure.Unavailable(CLOSED))
        val appended = store.open { appended(path, bytes) }
        if (appended is ProviderResult.Success) known.store(appended.value)
        return appended.map { }
    }

    override suspend fun flush(): ProviderResult<Unit> {
        if (closed.load()) return ProviderResult.Failure(FileFailure.Unavailable(CLOSED))
        return store.open { ProviderResult.Success(Unit) }
    }

    override suspend fun close(): ProviderResult<Unit> {
        closed.store(true)
        return ProviderResult.Success(Unit)
    }

    override fun toString(): String = "MemoryAppendChannel(size=$size, isClosed=$isClosed)"
}
