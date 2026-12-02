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

package com.davils.katalog.local.internal.host.fixture

import com.davils.katalog.local.Durability
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost

internal class WriteFixture(
    durability: Durability = Durability.Durable,
    isOwnerOnly: Boolean = false,
    isBeneath: Boolean = true,
) {
    private val options = HostOptions(durability = durability, isOwnerOnly = isOwnerOnly, uuids = fixedUuids)

    val disk = MemoryDisk(isCreatingBeneath = isBeneath)
    val root: MemoryNode.Directory = disk.root(posixRoot)
    val inner: MemoryNode.Directory = disk.directory(root, INNER)
    val host: LocalHost = hostOf(disk, options)
    val staging: String = fixedStaging()

    fun content(name: String): String {
        val file = root.children.getValue(name) as MemoryNode.File
        return file.content.decodeToString()
    }

    fun permissionsOf(node: MemoryNode.Directory, name: String): Set<HostPermission> =
        node.children.getValue(name).permissions

    fun write(path: String, content: String = NEW_CONTENT): HostResult<Unit> =
        host.write(path.split('/'), content.encodeToByteArray())

    fun move(paths: Pair<String, String>, replaces: Boolean = true): HostResult<Unit> =
        host.move(from = names(paths.first), to = names(paths.second), replaces = replaces)

    private fun names(path: String): List<String> = path.split('/').filter { name -> name.isNotEmpty() }

    companion object {
        const val NEW_CONTENT: String = "new"
    }
}
