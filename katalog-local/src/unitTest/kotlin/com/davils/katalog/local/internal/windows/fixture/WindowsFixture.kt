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

package com.davils.katalog.local.internal.windows.fixture

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.internal.host.DirectoryNode
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.done
import com.davils.katalog.local.internal.host.fixture.INNER
import com.davils.katalog.local.internal.host.fixture.lockTable
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.windows.WindowsCalls
import com.davils.katalog.local.internal.windows.WindowsDiskApi

private const val READ_LENGTH: Int = 64

internal class WindowsFixture(options: HostOptions = HostOptions()) {
    val api = FakeWindowsFileApi()
    val calls = WindowsCalls(api)
    val created: MutableList<Pair<HostPath, Boolean>> = ArrayList()
    val disk = WindowsDiskApi(calls) { path, isOwnerOnly ->
        created.add(path to isOwnerOnly)
        done
    }
    val inner: WindowsNode.Directory = api.directory(api.root, INNER)
    val host: LocalHost = opened(options)

    private fun opened(options: HostOptions): LocalHost {
        val opened = LocalHost.open(disk = disk, rootPath = windowsRoot, options = options, locks = lockTable())
        return opened.value()
    }

    fun root(): DirectoryNode = disk.openRoot(windowsRoot).value()

    fun read(vararg names: String): HostResult<String> {
        val bytes = host.read(names.toList(), offset = 0, length = READ_LENGTH)
        return bytes.map { read -> read.decodeToString() }
    }

    fun stat(vararg names: String): NodeAttributes = host.stat(names.toList(), followsLinks = false).value()

    fun list(vararg names: String): HostResult<List<String>> =
        host.list(names.toList()).map { listing -> listing.entries.map { entry -> entry.name } }
}
