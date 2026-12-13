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
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.files.FileChannel
import com.davils.katalog.files.list
import com.davils.katalog.local.internal.disk.Location
import com.davils.katalog.local.internal.disk.NameRules
import com.davils.katalog.local.internal.disk.OpenResources
import com.davils.katalog.local.internal.disk.Resolver
import com.davils.katalog.local.internal.disk.Session
import com.davils.katalog.local.internal.disk.Staging
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString

private const val END: Int = -1

internal class LocalReads(private val staging: Staging, private val resources: OpenResources) {
    suspend fun listed(resolver: Resolver, names: List<String>): List<DirectoryEntry> {
        val location = resolver.anyOf(names, isFollowingLeaf = true)
        LocalAttributes.checked(location, FileKind.Directory)
        val directory = location.directory()
        val found = directory.list().map { entry -> entry.name }
        staging.swept(directory, found)
        val style = directory.path.style
        val visible = found.filterNot(ReservedNames::isStaging)
        val duplicates = NameRules.foldedDuplicates(visible, style)
        val accepted = visible.filter { name -> NameRules.isValid(name, style) && name !in duplicates }
        return accepted.sorted().mapNotNull { name -> LocalAttributes.entryOf(Location(directory, listOf(name)), name) }
    }

    fun chunks(
        session: Session,
        names: List<String>,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> = flow {
        val end = length?.let { most -> endOf(offset, most) } ?: Long.MAX_VALUE
        val read = session.within(FileOperation.Read) { resolver ->
            val location = resolver.leafOf(names)
            LocalAttributes.checked(location, FileKind.File)
            val channel = resources.registered(location.file().open())
            try {
                channel.use { open -> emitted(channel = open, position = offset, end = end, chunkSize = chunkSize) }
            } finally {
                resources.remove(channel)
            }
            ProviderResult.Success(Unit)
        }
        if (read is ProviderResult.Failure) emit(read)
    }

    private fun endOf(offset: Long, length: Long): Long {
        val end = offset + length
        return end.takeIf { it >= offset } ?: Long.MAX_VALUE
    }

    private tailrec suspend fun FlowCollector<ProviderResult<ByteString>>.emitted(
        channel: FileChannel,
        position: Long,
        end: Long,
        chunkSize: Int,
    ) {
        val size = minOf(a = chunkSize.toLong(), b = end - position).toInt()
        val buffer = ByteArray(maxOf(a = size, b = 0))
        val count = END.takeIf { size <= 0 } ?: channel.read(at = position, into = buffer)
        if (count <= 0) return
        emit(ProviderResult.Success(ByteString(buffer, startIndex = 0, endIndex = count)))
        emitted(channel = channel, position = position + count, end = end, chunkSize = chunkSize)
    }
}
