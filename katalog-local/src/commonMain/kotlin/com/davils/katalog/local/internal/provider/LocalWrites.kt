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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.files.DiskFile
import com.davils.katalog.files.FileChannel
import com.davils.katalog.files.FileException
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.OpenOptions
import com.davils.katalog.files.deleteIfExists
import com.davils.katalog.local.internal.disk.HostAttributes
import com.davils.katalog.local.internal.disk.Location
import com.davils.katalog.local.internal.disk.OpenResources
import com.davils.katalog.local.internal.disk.ProviderConversions
import com.davils.katalog.local.internal.disk.ProviderFailures
import com.davils.katalog.local.internal.disk.Refused
import com.davils.katalog.local.internal.disk.Resolver
import com.davils.katalog.local.internal.disk.Staging
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString

private const val COPY_CHUNK: Int = 64 * 1_024
private const val SHARED_FILE: Int = 0x1A4
private const val OWNER_ONLY_FILE: Int = 0x180

private val stagedOptions: OpenOptions.() -> Unit = {
    createNew()
    ownerOnly()
}

internal class LocalWrites(
    private val staging: Staging,
    private val directories: LocalDirectories,
    private val resources: OpenResources,
    isOwnerOnly: Boolean,
) {
    private val createdMode: Int = OWNER_ONLY_FILE.takeIf { isOwnerOnly } ?: SHARED_FILE

    suspend fun written(
        resolver: Resolver,
        names: List<String>,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): Location {
        directories.created(resolver, names.dropLast(1))
        val location = resolver.parentOf(names)
        val existing = location.infoOrNull()
        refuse(existing, mode)
        val content = Content(
            kept = existing.takeIf { mode == WriteMode.Append },
            chunks = chunks,
            maxSize = maxSize,
        )
        staged(location = location, content = content, existing = existing, isNew = mode == WriteMode.CreateNew)
        return location
    }

    private fun refuse(existing: FileInfo?, mode: WriteMode) {
        val kind = existing?.let(ProviderConversions::kindOf)
        val refusal = kind?.takeIf { found -> found != FileKind.File }?.let { found ->
            FileFailure.WrongKind(expected = FileKind.File, actual = found)
        } ?: FileFailure.AlreadyExists.takeIf { kind != null && mode == WriteMode.CreateNew }
        if (refusal != null) throw Refused(refusal)
    }

    private suspend fun staged(location: Location, content: Content, existing: FileInfo?, isNew: Boolean) {
        val stagedFile = location.sibling(staging.next())
        try {
            filled(stagedFile, location, content)
            HostAttributes.kept(staged = stagedFile, kept = existing?.permissions, mode = createdMode)
            stagedFile.moveTo(location.file()) { if (!isNew) overwrite() }
        } finally {
            withContext(NonCancellable) { attempted { stagedFile.deleteIfExists() } }
        }
        directories.synced(location.parent())
    }

    private suspend fun filled(stagedFile: DiskFile, location: Location, content: Content) {
        stagedFile.open(stagedOptions).use { open ->
            resources.registered(open)
            try {
                val maxSize = content.maxSize
                var position = content.kept?.let { old ->
                    copied(channel = open, location = location, old = old, maxSize = maxSize)
                } ?: 0L
                content.chunks.collect { chunk ->
                    position = appended(channel = open, position = position, chunk = chunk, maxSize = maxSize)
                }
                open.sync()
            } finally {
                resources.remove(open)
            }
        }
    }

    private suspend fun copied(channel: FileChannel, location: Location, old: FileInfo, maxSize: Long): Long {
        val size = old.size.bytes
        if (size > maxSize) throw Refused(tooLarge(actual = size, maxSize = maxSize))
        return location.reading { source -> copiedFrom(source = source, target = channel, position = 0L) }
    }

    private tailrec suspend fun copiedFrom(source: FileChannel, target: FileChannel, position: Long): Long {
        val buffer = ByteArray(COPY_CHUNK)
        val count = source.read(at = position, into = buffer)
        if (count <= 0) return position
        writtenFully(channel = target, at = position, bytes = buffer, length = count)
        return copiedFrom(source = source, target = target, position = position + count)
    }

    private suspend fun appended(channel: FileChannel, position: Long, chunk: ByteString, maxSize: Long): Long {
        val end = position + chunk.size
        if (end > maxSize) throw Refused(tooLarge(actual = end, maxSize = maxSize))
        try {
            writtenFully(channel = channel, at = position, bytes = chunk.toByteArray(), length = chunk.size)
        } catch (failure: FileException) {
            val refusal = ProviderFailures.full(
                error = failure.error,
                operation = FileOperation.Write,
                attempted = end,
                written = position,
            )
            throw Refused(refusal)
        }
        return end
    }

    private tailrec suspend fun writtenFully(
        channel: FileChannel,
        at: Long,
        bytes: ByteArray,
        length: Int,
        offset: Int = 0
    ) {
        if (offset >= length) return
        val count = channel.write(at = at + offset, from = bytes, offset = offset, length = length - offset)
        writtenFully(channel = channel, at = at, bytes = bytes, length = length, offset = offset + count)
    }

    private fun tooLarge(actual: Long, maxSize: Long): FileFailure =
        FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = actual, allowed = maxSize)

    private class Content(val kept: FileInfo?, val chunks: Flow<ByteString>, val maxSize: Long)
}
