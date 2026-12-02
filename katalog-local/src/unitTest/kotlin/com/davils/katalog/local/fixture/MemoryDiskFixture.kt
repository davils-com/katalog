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

import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.MemoryNode
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.testing.ProviderFixture
import com.davils.katalog.testing.ProviderSeed

internal object MemoryDiskFixture : ProviderFixture {
    override suspend fun provider(seed: ProviderSeed): FileProvider {
        val disk = MemoryDisk()
        val root = disk.root(posixRoot)
        seed.directories.forEach { directory -> directoryOf(disk, root, directory.split('/')) }
        seed.files.forEach { (path, content) ->
            val names = path.split('/')
            val parent = directoryOf(disk, root, names.dropLast(1))
            disk.bytes(parent, names.last(), content.toByteArray())
        }
        return Platforms.provider(Platforms.of(disk))
    }

    override fun toString(): String = "MemoryDiskFixture"

    private fun directoryOf(disk: MemoryDisk, root: MemoryNode.Directory, names: List<String>): MemoryNode.Directory =
        names.fold(root) { parent, name ->
            parent.children[name] as? MemoryNode.Directory ?: disk.directory(parent, name)
        }
}
