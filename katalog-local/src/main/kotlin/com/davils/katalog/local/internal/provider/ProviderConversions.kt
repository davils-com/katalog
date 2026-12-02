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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FilePermission
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.watch.WatchHint
import com.davils.katalog.local.internal.watch.WatchKind
import kotlin.time.Instant

internal object ProviderConversions {
    private val kinds: Map<NodeKind, FileKind> = mapOf(
        NodeKind.File to FileKind.File,
        NodeKind.Directory to FileKind.Directory,
        NodeKind.SymbolicLink to FileKind.SymbolicLink,
        NodeKind.Other to FileKind.Other,
    )

    private val permissions: Map<HostPermission, FilePermission> = mapOf(
        HostPermission.OwnerRead to FilePermission.OwnerRead,
        HostPermission.OwnerWrite to FilePermission.OwnerWrite,
        HostPermission.OwnerExecute to FilePermission.OwnerExecute,
        HostPermission.GroupRead to FilePermission.GroupRead,
        HostPermission.GroupWrite to FilePermission.GroupWrite,
        HostPermission.GroupExecute to FilePermission.GroupExecute,
        HostPermission.OthersRead to FilePermission.OthersRead,
        HostPermission.OthersWrite to FilePermission.OthersWrite,
        HostPermission.OthersExecute to FilePermission.OthersExecute,
    )

    private val writing: Set<HostPermission> =
        setOf(HostPermission.OwnerWrite, HostPermission.GroupWrite, HostPermission.OthersWrite)

    private val whole: RelativePath = RelativePath.EMPTY

    fun kindOf(kind: NodeKind): FileKind = kinds.getValue(kind)

    fun attributesOf(node: NodeAttributes, name: String?, linkTarget: String?): FileAttributes = FileAttributes(
        kind = kindOf(node.kind),
        size = node.size.takeIf { node.kind == NodeKind.File } ?: 0L,
        modifiedAt = Instant.fromEpochMilliseconds(node.modifiedMillis),
        permissions = permissionsOf(node.permissions),
        isHidden = name?.startsWith('.') == true,
        isReadOnly = HostPermission.OwnerWrite !in node.permissions,
        linkTarget = linkTarget,
    )

    fun permissionsOf(granted: Set<HostPermission>): FilePermissions =
        FilePermissions.of(granted.map { permission -> permissions.getValue(permission) })

    fun hostPermissionsOf(granted: FilePermissions): Set<HostPermission> {
        val posix = permissions.filterValues { permission -> permission in granted }.keys
        return posix - writing.takeIf { FilePermission.ReadOnly in granted }.orEmpty()
    }

    fun hintOf(hint: WatchHint): ProviderHint {
        val path = RelativePath.parseOrNull(hint.names.joinToString(separator = "/"))
            ?: return ProviderHint.Resync(whole, isRecursive = true)
        return when (hint.kind) {
            WatchKind.Overflow -> ProviderHint.Resync(path, isRecursive = true)

            WatchKind.RootChanged -> ProviderHint.Resync(whole, isRecursive = true)

            WatchKind.Created,
            WatchKind.Modified,
            WatchKind.Removed,
            WatchKind.RenamedFrom,
            WatchKind.RenamedTo,
            WatchKind.Attributes,
            -> ProviderHint.Touched(path)
        }
    }
}
