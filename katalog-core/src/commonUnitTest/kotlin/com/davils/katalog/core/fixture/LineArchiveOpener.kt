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

package com.davils.katalog.core.fixture

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.memory.memoryProvider
import com.davils.katalog.core.provider.ArchiveOpener
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.append
import kotlinx.io.bytestring.buildByteString
import kotlinx.io.bytestring.decodeToString

class LineArchiveOpener(private val skipped: Int = 0) : ArchiveOpener {
    val opened: MutableList<MemoryProvider> = mutableListOf()

    var calls: Int = 0
        private set

    override suspend fun open(source: ArchiveSource): ProviderResult<FileProvider>? {
        calls++
        val head = read(source = source, offset = 0L, length = ARCHIVE_MAGIC.length.toLong())
        val isArchive = head?.decodeToString() == ARCHIVE_MAGIC
        val all = read(source = source, offset = 0L, length = source.attributes.size).takeIf { isArchive }
        val unreadable = ProviderResult.Failure(FileFailure.Corrupt("unreadable")).takeIf { head == null }
        return unreadable ?: all?.let { bytes -> ProviderResult.Success(reported(opened(bytes))) }
    }

    private fun reported(provider: MemoryProvider): FileProvider =
        SkippingArchive(delegate = provider, skippedEntries = skipped).takeIf { skipped > 0 } ?: provider

    private fun opened(all: ByteString): MemoryProvider {
        val provider = memoryProvider()
        val body = all.decodeToString().removePrefix(ARCHIVE_MAGIC)
        val lines = body.lines().filter { line -> ARCHIVE_SEPARATOR in line }
        lines.forEach { line ->
            provider.put(path = line.substringBefore(ARCHIVE_SEPARATOR), text = line.substringAfter(ARCHIVE_SEPARATOR))
        }
        opened += provider
        return provider
    }

    private suspend fun read(source: ArchiveSource, offset: Long, length: Long): ByteString? {
        val chunks = source.read(offset, length).toList()
        val parts = chunks.map { chunk -> chunk.getOrNull() }
        if (null in parts) return null
        return buildByteString { parts.forEach { part -> append(checkNotNull(part)) } }
    }
}
