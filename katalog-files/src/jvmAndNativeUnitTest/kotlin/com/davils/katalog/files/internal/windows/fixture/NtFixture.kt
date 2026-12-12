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

package com.davils.katalog.files.internal.windows.fixture

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.katalog.files.internal.windows.NtDisk

internal class NtFixture {
    val api: FakeNtApi = FakeNtApi()
    val disk: NtDisk = NtDisk(api)
    val data: NtNode.Directory = api.directory(api.root, "data")
    val dataPath: FilePath = FilePath.parse("C:\\data", PathStyle.Windows)
    val handle: DirectoryHandle by lazy { root() }

    fun root(): DirectoryHandle = checkNotNull(disk.openDirectory(dataPath).valueOrNull())

    fun opened(name: String, request: OpenRequest): FileHandle {
        val opened = handle.openFile(name, request)
        return opened.ok()
    }
}
