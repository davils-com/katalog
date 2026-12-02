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

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant

class CancellingProvider : FileProvider {
    override suspend fun attributes(path: RelativePath): ProviderResult<FileAttributes> = ProviderResult.Success(FILE)

    override suspend fun list(path: RelativePath): ProviderResult<List<DirectoryEntry>> =
        ProviderResult.Success(emptyList())

    override fun read(
        path: RelativePath,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ): Flow<ProviderResult<ByteString>> = flow { throw CancellationException("cancelled by the provider") }

    override suspend fun close() = Unit

    private companion object {
        val FILE: FileAttributes =
            FileAttributes(FileKind.File, size = 1L, modifiedAt = Instant.fromEpochMilliseconds(0L))
    }
}
