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

package com.davils.katalog.testing.fixture

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.memory.MemoryProvider
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WritableProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString

class GreedyProvider(private val delegate: MemoryProvider) : WritableProvider by delegate {
    override suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes> {
        chunks.collect { }
        return ProviderResult.Failure(FileFailure.Unavailable("greedy"))
    }
}
