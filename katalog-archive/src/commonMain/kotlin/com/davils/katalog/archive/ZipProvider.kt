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

@file:OptIn(ExperimentalAtomicApi::class, DavilsInternal::class)

package com.davils.katalog.archive

import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.name.ArchiveNode
import com.davils.katalog.archive.internal.provider.EntryReads
import com.davils.katalog.archive.internal.zip.ZipArchive
import com.davils.katalog.archive.internal.zip.ZipEntry
import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ArchiveProvider
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ProviderResult
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Instant

/**
 * A ZIP or JAR archive opened by a [ZipOpener], read-only.
 *
 * The provider reads the archive through the file it lies in, a range at a time, and never stages it on a disk.
 * Entries with unsafe names are left out and listed in [skipped], which only a caller that holds the provider can
 * read; a file system that opens the archive itself, for a mount of the archive or a path that lies in one, reports
 * their number through [skippedEntries] as an event, a meter and a record of its logging, and
 * `Mount.skippedEntries` tells it. Encrypted entries and entries of a compression
 * method other than stored and deflated are listed but fail to be read with `FileFailure.Unsupported`. Every read of
 * a whole entry is checked against its size and its CRC-32; a mismatch fails the read with `FileFailure.Corrupt`
 * after the bytes read so far. A part of a stored entry is read in place; a part of a deflated entry is read from
 * the entry inflated into memory, which [ZipLimits.maxInMemorySize] bounds. The provider is safe to use from several
 * coroutines at once.
 *
 * @since 1.0.0
 */
public class ZipProvider internal constructor(
    private val archive: ZipArchive,
    private val modifiedAt: Instant,
    limits: ReadLimits,
) : ArchiveProvider {
    private val reads: EntryReads = EntryReads(archive, limits)
    private val closed: AtomicBoolean = AtomicBoolean(false)

    /**
     * The entries left out because their names are unsafe, in the order of the central directory.
     *
     * @since 1.0.0
     */
    public val skipped: List<SkippedEntry> = archive.index.skipped.immutableList()

    /**
     * The number of entries in [skipped].
     *
     * @since 2.0.0
     */
    override val skippedEntries: Int get() = skipped.size

    /**
     * The bytes in front of the archive, such as the program of a self-extracting archive; `0` for a plain archive.
     *
     * @since 1.0.0
     */
    public val prepended: Long = archive.index.prepended

    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> =
        found(path) { node -> ProviderResult.Success(attributesOf(node)) }

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> = found(path) { node ->
        val entries = node.children.map { child -> DirectoryEntry(name = child.name, attributes = attributesOf(child)) }
        val wrong = wrongKind(expected = FileKind.Directory, actual = FileKind.File)
        ProviderResult.Success(entries).takeIf { node.isDirectory } ?: wrong
    }

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> {
        require(offset >= 0L && chunkSize > 0) { "A read needs an offset of zero or more and a positive chunk size" }
        return when (val target = fileOf(path)) {
            is ProviderResult.Success -> {
                ranged(
                    entry = target.value,
                    offset = offset,
                    length = length,
                    chunkSize = chunkSize,
                )
            }

            is ProviderResult.Failure -> {
                flowOf(target)
            }
        }
    }

    override suspend fun close() {
        closed.store(true)
        reads.clear()
    }

    override fun toString(): String = "ZipProvider(entries=${archive.index.entries.size}, skipped=${skipped.size})"

    private inline fun <T> found(path: RelativePath, block: (ArchiveNode) -> ProviderResult<T>): ProviderResult<T> {
        val node = archive.index.tree
            .node(path.segments)
            .takeUnless { closed.load() }
        val failure = FileFailure.Unavailable(CLOSED).takeIf { closed.load() } ?: FileFailure.NotFound
        return node?.let(block) ?: ProviderResult.Failure(failure)
    }

    private fun fileOf(path: RelativePath): ProviderResult<ZipEntry> = found(path) { node -> fileResultOf(node) }

    private fun fileResultOf(node: ArchiveNode): ProviderResult<ZipEntry> {
        val wrong = wrongKind(expected = FileKind.File, actual = FileKind.Directory)
        val entry = node.entry?.takeUnless { node.isDirectory } ?: return wrong
        val unsupported = ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Read))
        return ProviderResult.Success(entry).takeIf { entry.unsupported == null } ?: unsupported
    }

    private fun ranged(entry: ZipEntry, offset: Long, length: Long?, chunkSize: Int): Flow<ProviderResult<ByteString>> {
        val start = minOf(a = offset, b = entry.size)
        val end = start + minOf(a = length ?: Long.MAX_VALUE, b = entry.size - start)
        val chunks = reads.read(entry = entry, start = start, end = end, chunkSize = chunkSize)
        return chunks.takeIf { start < end } ?: emptyFlow()
    }

    private fun attributesOf(node: ArchiveNode): FileAttributes {
        val entry = node.entry
        val file = entry?.takeUnless { node.isDirectory }
        val modified = entry?.let { found -> Instant.fromEpochSeconds(found.modifiedEpochSeconds) } ?: modifiedAt
        return FileAttributes(
            kind = FileKind.Directory.takeIf { node.isDirectory } ?: FileKind.File,
            size = file?.size ?: 0L,
            modifiedAt = modified,
            isReadOnly = true,
        )
    }

    private fun wrongKind(expected: FileKind, actual: FileKind): ProviderResult.Failure =
        ProviderResult.Failure(FileFailure.WrongKind(expected = expected, actual = actual))

    private companion object {
        private const val CLOSED: String = "the archive was closed"
    }
}
