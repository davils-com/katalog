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

package com.davils.katalog.archive.internal.provider

import com.davils.katalog.archive.internal.ArchiveLimit
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.zip.ZipArchive
import com.davils.katalog.archive.internal.zip.ZipEntry
import com.davils.katalog.core.provider.ProviderResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.bytestring.ByteString

internal class EntryReads(private val archive: ZipArchive, private val limits: ReadLimits) {
    private val lock: Mutex = Mutex()
    private var cached: Pair<Int, ByteString>? = null

    fun read(entry: ZipEntry, start: Long, end: Long, chunkSize: Int): Flow<ProviderResult<ByteString>> {
        val isWhole = start == 0L && end == entry.size
        val chunks = flow {
            when (isWhole) {
                true -> whole(entry, chunkSize)
                false -> part(entry = entry, start = start, end = end, chunkSize = chunkSize)
            }
        }
        val results: Flow<ProviderResult<ByteString>> = chunks.map { chunk -> ProviderResult.Success(chunk) }
        return results.catch { cause -> emit(ProviderResult.Failure(failureOf(cause) ?: throw cause)) }
    }

    suspend fun clear() {
        lock.withLock { cached = null }
    }

    private suspend fun FlowCollector<ByteString>.whole(entry: ZipEntry, chunkSize: Int) {
        val stream = archive.stream(entry)
        do {
            val chunk = stream.read()
            chunk?.let { found -> split(found, chunkSize) }
        } while (chunk != null)
    }

    private suspend fun FlowCollector<ByteString>.part(entry: ZipEntry, start: Long, end: Long, chunkSize: Int) {
        val isDeflated = archive.checkReadable(entry)
        when (isDeflated) {
            true -> split(inflated(entry).substring(startIndex = start.toInt(), endIndex = end.toInt()), chunkSize)
            false -> stored(entry = entry, start = start, end = end, chunkSize = chunkSize)
        }
    }

    private suspend fun FlowCollector<ByteString>.stored(entry: ZipEntry, start: Long, end: Long, chunkSize: Int) {
        var position = start
        while (position < end) {
            val length = minOf(a = end - position, b = chunkSize.toLong()).toInt()
            emit(ByteString(archive.storedBytes(entry = entry, offset = position, length = length)))
            position += length
        }
    }

    private suspend fun inflated(entry: ZipEntry): ByteString = lock.withLock {
        val hit = cached?.takeIf { (position, _) -> position == entry.position }?.second
        hit ?: archive.readAll(entry, ArchiveLimit.InMemorySize, limits.maxInMemorySize).also { bytes ->
            cached = entry.position to bytes
        }
    }

    private suspend fun FlowCollector<ByteString>.split(bytes: ByteString, chunkSize: Int) {
        var position = 0
        while (position < bytes.size) {
            val next = minOf(a = position + chunkSize, b = bytes.size)
            emit(bytes.substring(startIndex = position, endIndex = next))
            position = next
        }
    }
}
