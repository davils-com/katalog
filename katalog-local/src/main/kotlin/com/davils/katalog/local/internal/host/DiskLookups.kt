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

package com.davils.katalog.local.internal.host

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle

internal interface DiskLookups {
    val style: PathStyle

    val isCreatingBeneath: Boolean

    fun openRoot(path: HostPath): HostResult<DirectoryNode>

    fun attributes(parent: DirectoryNode, name: String): HostResult<NodeAttributes>

    fun openDirectory(parent: DirectoryNode, name: String): HostResult<DirectoryNode>

    fun openFile(parent: DirectoryNode, name: String, mode: OpenMode, isOwnerOnly: Boolean): HostResult<FileNode>

    fun readLink(parent: DirectoryNode, name: String): HostResult<String>
}
