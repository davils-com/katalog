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

package com.davils.katalog.testing.archive

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.limit.ArchiveLimits
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.ProviderResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString
import kotlin.time.Instant

/**
 * An [ArchiveSource] over bytes in memory, so that an `ArchiveOpener` can be tested without a file system.
 *
 * A read hands out its range in chunks of at most [chunkSize] bytes and clamps it at the end of [bytes]; with a
 * [failure], every read fails with it instead.
 *
 * @property bytes the content of the archive file.
 * @property path the path of the archive file; `test://archive.zip` by default.
 * @property limits the archive limits of the file system; `ArchiveLimits.DEFAULT` by default.
 * @property chunkSize the largest chunk of a read; 4 096 bytes by default.
 * @property failure the failure of every read, or `null` to read [bytes]; `null` by default.
 * @param modifiedAt the time the archive file was last modified; the start of the Unix epoch by default.
 * @throws IllegalArgumentException if [chunkSize] is not positive.
 * @since 1.0.0
 */
public class ByteArchiveSource(
    public val bytes: ByteString,
    override val path: Path = Path.parse(DEFAULT_PATH),
    override val limits: ArchiveLimits = ArchiveLimits.DEFAULT,
    public val chunkSize: Int = DEFAULT_CHUNK_SIZE,
    public val failure: FileFailure? = null,
    modifiedAt: Instant = Instant.fromEpochSeconds(0L),
) : ArchiveSource {
    init {
        require(chunkSize > 0) { "The chunk size of a source must be positive" }
    }

    override val attributes: FileAttributes =
        FileAttributes(kind = FileKind.File, size = bytes.size.toLong(), modifiedAt = modifiedAt)

    override fun read(offset: Long, length: Long): Flow<ProviderResult<ByteString>> = flow {
        failure?.let { found -> emit(ProviderResult.Failure(found)) }
        val start = minOf(a = offset, b = bytes.size.toLong()).toInt()
        val end = start + minOf(a = length, b = bytes.size.toLong() - start).toInt()
        var position = start
        while (failure == null && position < end) {
            val next = minOf(a = position + chunkSize, b = end)
            emit(ProviderResult.Success(bytes.substring(startIndex = position, endIndex = next)))
            position = next
        }
    }

    override fun toString(): String = "ByteArchiveSource(size=${bytes.size})"

    private companion object {
        private const val DEFAULT_PATH: String = "test://archive.zip"
        private const val DEFAULT_CHUNK_SIZE: Int = 4_096
    }
}
