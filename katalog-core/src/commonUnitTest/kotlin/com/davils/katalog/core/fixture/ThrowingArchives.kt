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

import com.davils.katalog.core.provider.ArchiveOpener
import com.davils.katalog.core.provider.ArchiveSource
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.map

class ThrowingArchives(private val delegate: LineArchiveOpener = LineArchiveOpener()) : ArchiveOpener {
    override suspend fun open(source: ArchiveSource): ProviderResult<FileProvider>? =
        delegate.open(source)?.map { provider -> ThrowingArchive(provider) }

    private class ThrowingArchive(private val provider: FileProvider) : FileProvider by provider {
        override suspend fun close() {
            provider.close()
            error(ThrowingProvider.SECRET)
        }
    }
}
