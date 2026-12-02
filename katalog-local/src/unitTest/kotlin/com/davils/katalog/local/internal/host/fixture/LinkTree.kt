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

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.map

private const val READ_LENGTH: Int = 64

internal class LinkTree(
    policy: SymbolicLinkPolicy = SymbolicLinkPolicy.FollowInsideRoot,
    style: PathStyle = PathStyle.Posix,
) {
    private val rootPath: HostPath = posixRoot.takeIf { style == PathStyle.Posix } ?: windowsRoot

    val disk = MemoryDisk(style = style)
    val root: MemoryNode.Directory = disk.root(rootPath)
    val inner: MemoryNode.Directory = disk.directory(root, INNER)
    val host: LocalHost

    init {
        disk.file(inner, FILE, content = CONTENT)
        host = hostOf(disk = disk, options = HostOptions(links = policy), root = rootPath)
    }

    fun link(entry: Pair<String, String>) {
        disk.link(root, entry.first, target = entry.second)
    }

    fun read(vararg names: String): HostResult<String> {
        val bytes = host.read(names.toList(), offset = 0, length = READ_LENGTH)
        return bytes.map { read -> read.decodeToString() }
    }
}
