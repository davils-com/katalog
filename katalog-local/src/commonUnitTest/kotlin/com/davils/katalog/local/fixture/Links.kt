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

package com.davils.katalog.local.fixture

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FilePath
import com.davils.katalog.local.LocalProvider
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.decodeToString

internal suspend fun DiskDirectory.linked(name: String, target: String) {
    link(name).create(FilePath.parse(target, path.style))
}

internal suspend fun LocalProvider.text(path: String): ProviderResult<String> {
    val chunks = read(path = RelativePath.parse(path), offset = 0, length = null, chunkSize = 64).toList()
    val failure = chunks.firstOrNull { chunk -> chunk is ProviderResult.Failure } as? ProviderResult.Failure
    if (failure != null) return failure
    val text = chunks.joinToString(separator = "") { chunk -> chunk.valueOf().decodeToString() }
    return ProviderResult.Success(text)
}
