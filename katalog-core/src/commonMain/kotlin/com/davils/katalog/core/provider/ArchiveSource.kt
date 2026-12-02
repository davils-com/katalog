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

package com.davils.katalog.core.provider

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.limit.ArchiveLimits
import com.davils.katalog.core.path.Path
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString

/**
 * The file an [ArchiveOpener] opens: its path, its attributes and ranged reads of its content.
 *
 * A source reads through the provider that holds the file, with the timeout and the bulkhead of its mount, and
 * never stages the file on a disk or in memory. It stays usable for as long as the provider the opener returned is
 * open; the file system keeps both open while a stream reads from them.
 *
 * @since 1.0.0
 */
public interface ArchiveSource {
    /**
     * The path of the archive file.
     *
     * @since 1.0.0
     */
    public val path: Path

    /**
     * The attributes of the archive file when it was opened; its [FileAttributes.size] bounds every read.
     *
     * @since 1.0.0
     */
    public val attributes: FileAttributes

    /**
     * The limits the archive is held to.
     *
     * @since 1.0.0
     */
    public val limits: ArchiveLimits

    /**
     * Returns a cold flow of the bytes from [offset] on, at most [length] of them, in chunks.
     *
     * A failure of the provider, such as [FileFailure.NotFound] after the file was deleted, is the last element. A
     * change of the file while a stream reads it is not detected here; the file system opens the archive again for
     * the next operation once the size or the time of change of the file differ from [attributes].
     *
     * @param offset the first byte, not negative.
     * @param length the most bytes, not negative.
     * @return the chunks.
     * @since 1.0.0
     */
    public fun read(offset: Long, length: Long): Flow<ProviderResult<ByteString>>
}
