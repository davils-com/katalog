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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.local.internal.host.HostReader
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.failureOrNull
import com.davils.katalog.local.internal.host.use
import com.davils.katalog.local.internal.host.valueOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString
import java.nio.ByteBuffer

internal object LocalReads {
    private const val END: Int = -1

    fun listed(host: LocalHost, names: List<String>): ProviderResult<List<DirectoryEntry>> =
        when (val listing = host.list(names)) {
            is HostResult.Ok -> ProviderResult.Success(
                listing.value.entries.map { entry ->
                    val attributes = LocalWrites.attributesOf(
                        host = host,
                        names = names + entry.name,
                        node = entry.attributes,
                    )
                    DirectoryEntry(entry.name, attributes)
                },
            )

            is HostResult.Failed -> ProviderFailures.failed(
                ProviderFailures.kinded(
                    host = host,
                    names = names,
                    failure = listing.failure,
                    operation = FileOperation.List,
                    expected = FileKind.Directory,
                ),
            )
        }

    fun chunks(
        opener: () -> HostResult<LocalHost>,
        names: List<String>,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> = flow {
        when (val reader = readerOf(opener(), names)) {
            is ProviderResult.Success -> reader.value.use { opened ->
                val end = length?.let { most -> endOf(offset, most) } ?: Long.MAX_VALUE
                emitted(reader = opened, position = offset, end = end, chunkSize = chunkSize)
            }

            is ProviderResult.Failure -> emit(reader)
        }
    }

    private fun readerOf(opened: HostResult<LocalHost>, names: List<String>): ProviderResult<HostReader> =
        when (opened) {
            is HostResult.Ok -> readerOf(opened.value, names)
            is HostResult.Failed -> ProviderFailures.failed(ProviderFailures.of(opened.failure, FileOperation.Read))
        }

    private fun readerOf(host: LocalHost, names: List<String>): ProviderResult<HostReader> =
        when (val reader = host.openReader(names)) {
            is HostResult.Ok -> ProviderResult.Success(reader.value)

            is HostResult.Failed -> ProviderFailures.failed(
                ProviderFailures.kinded(
                    host = host,
                    names = names,
                    failure = reader.failure,
                    operation = FileOperation.Read,
                    expected = FileKind.File,
                ),
            )
        }

    private fun endOf(offset: Long, length: Long): Long {
        val end = offset + length
        return end.takeIf { it >= offset } ?: Long.MAX_VALUE
    }

    private tailrec suspend fun FlowCollector<ProviderResult<ByteString>>.emitted(
        reader: HostReader,
        position: Long,
        end: Long,
        chunkSize: Int,
    ) {
        val size = minOf(a = chunkSize.toLong(), b = end - position).toInt()
        val buffer = ByteBuffer.allocate(maxOf(a = size, b = 0))
        val read = HostResult.Ok(END).takeIf { size <= 0 } ?: reader.read(position, buffer)
        val count = read.valueOrNull() ?: END
        read.failureOrNull()?.let { failure ->
            emit(
                ProviderFailures.failed(ProviderFailures.of(failure, FileOperation.Read)),
            )
        }
        if (count <= 0) return
        emit(ProviderResult.Success(ByteString(buffer.array(), startIndex = 0, endIndex = count)))
        emitted(reader = reader, position = position + count, end = end, chunkSize = chunkSize)
    }
}
