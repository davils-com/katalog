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
import com.davils.katalog.local.LocalProvider
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.MemoryNode
import com.davils.katalog.local.internal.host.fixture.posixRoot
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString

internal const val NOTES: String = "a.md"

private const val LIMIT: Long = 64

internal class WrittenProvider(val disk: MemoryDisk = MemoryDisk()) {
    val root: MemoryNode.Directory = disk.root(posixRoot)
    val provider: LocalProvider = Platforms.provider(Platforms.of(disk))

    init {
        disk.file(root, NOTES, content = "hello")
    }

    fun content(name: String): String {
        val file = root.children.getValue(name) as MemoryNode.File
        return file.content.decodeToString()
    }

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
