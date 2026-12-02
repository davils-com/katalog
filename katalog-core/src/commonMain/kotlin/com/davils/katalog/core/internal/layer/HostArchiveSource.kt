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

package com.davils.katalog.core.internal.layer

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.limit.ArchiveLimits
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.ProviderResult
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString

internal class HostArchiveSource(
    override val path: Path,
    override val attributes: FileAttributes,
    override val limits: ArchiveLimits,
    private val reader: (offset: Long, length: Long) -> Flow<ProviderResult<ByteString>>,
) : ArchiveSource {
    override fun read(offset: Long, length: Long): Flow<ProviderResult<ByteString>> {
        require(offset >= 0L && length >= 0L) { "A range of an archive must not be negative" }
        return reader(offset, length)
    }

    override fun toString(): String = "HostArchiveSource(size=${attributes.size})"
}
