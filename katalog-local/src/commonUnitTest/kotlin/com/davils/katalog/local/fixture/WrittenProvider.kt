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

import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.list
import com.davils.katalog.files.readText
import com.davils.katalog.files.write
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.LocalProviderBuilder
import com.davils.katalog.local.internal.provider.LocalPlatform
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.encodeToByteString

internal const val NOTES: String = "a.md"
internal const val HELLO: String = "hello"

private const val LIMIT: Long = 64

internal class WrittenProvider(val root: DiskDirectory, val provider: LocalProvider) {
    suspend fun content(name: String): String = root.file(name).readText()

    suspend fun names(): List<String> = root.list().map { entry -> entry.name }

    suspend fun write(
        path: String,
        mode: WriteMode = WriteMode.Replace,
        maxSize: Long = LIMIT,
        text: String = "new",
    ): ProviderResult<*> = provider.write(
        path = RelativePath.parse(path),
        chunks = flowOf(text.encodeToByteString()),
        mode = mode,
        maxSize = maxSize,
    )
}

internal suspend fun written(
    platform: LocalPlatform = LocalPlatform.current,
    configure: LocalProviderBuilder.() -> Unit = {},
    block: suspend (WrittenProvider) -> Unit,
) {
    scratch { root ->
        root.file(NOTES).write(HELLO)
        val provider = Platforms.provider(root = root, platform = platform, block = configure)
        try {
            block(WrittenProvider(root, provider))
        } finally {
            withContext(NonCancellable) { provider.close() }
        }
    }
}
