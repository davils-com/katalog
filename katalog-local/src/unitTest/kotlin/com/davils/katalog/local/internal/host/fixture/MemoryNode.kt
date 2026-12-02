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

import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeIdentity

internal sealed class MemoryNode(val id: Long) {
    var permissions: Set<HostPermission> = HostPermission.sharedFile
    var modifiedMillis: Long = 0
    var hasIdentity: Boolean = true

    val identity: NodeIdentity? get() = NodeIdentity("memory:$id").takeIf { hasIdentity }

    class Directory(id: Long) : MemoryNode(id) {
        val children: LinkedHashMap<String, MemoryNode> = LinkedHashMap()
    }

    class File(id: Long, var content: ByteArray) : MemoryNode(id) {
        var sharedHolders: Int = 0
        var isExclusive: Boolean = false
    }

    class Link(id: Long, val target: String) : MemoryNode(id)

    class Device(id: Long) : MemoryNode(id)
}
