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

package com.davils.katalog.archive.fixture

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.limit.ArchiveLimits
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.testing.archive.ByteArchiveSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString

internal class ScriptedSource(
    private val delegate: ByteArchiveSource,
    private val failure: suspend () -> ProviderResult<ByteString>,
) : ArchiveSource {
    var reads: Int = 0
        private set

    var healthyReads: Int = Int.MAX_VALUE

    override val path: Path get() = delegate.path

    override val attributes: FileAttributes get() = delegate.attributes

    override val limits: ArchiveLimits get() = delegate.limits

    override fun read(offset: Long, length: Long): Flow<ProviderResult<ByteString>> {
        reads++
        val isHealthy = reads <= healthyReads
        return delegate.read(offset, length).takeIf { isHealthy } ?: flow { emit(failure()) }
    }
}
