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

package com.davils.katalog.local.internal.posix

import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.NodeKind
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileAttribute
import java.nio.file.attribute.PosixFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

internal object PosixAttributes {
    private val permissions: Map<HostPermission, PosixFilePermission> = mapOf(
        HostPermission.OwnerRead to PosixFilePermission.OWNER_READ,
        HostPermission.OwnerWrite to PosixFilePermission.OWNER_WRITE,
        HostPermission.OwnerExecute to PosixFilePermission.OWNER_EXECUTE,
        HostPermission.GroupRead to PosixFilePermission.GROUP_READ,
        HostPermission.GroupWrite to PosixFilePermission.GROUP_WRITE,
        HostPermission.GroupExecute to PosixFilePermission.GROUP_EXECUTE,
        HostPermission.OthersRead to PosixFilePermission.OTHERS_READ,
        HostPermission.OthersWrite to PosixFilePermission.OTHERS_WRITE,
        HostPermission.OthersExecute to PosixFilePermission.OTHERS_EXECUTE,
    )

    fun of(attributes: BasicFileAttributes, posix: Set<PosixFilePermission>, owner: Owner? = null): NodeAttributes =
        NodeAttributes(
            kind = kindOf(attributes),
            size = attributes.size(),
            modifiedMillis = attributes.lastModifiedTime().toMillis(),
            permissions = permissions.filterValues { permission -> permission in posix }.keys,
            identity = attributes.fileKey()?.let { key -> NodeIdentity(key.toString()) },
            owner = owner?.user,
            group = owner?.group,
        )

    fun of(attributes: PosixFileAttributes): NodeAttributes {
        val owner = Owner(user = attributes.owner().name, group = attributes.group().name)
        return of(attributes, attributes.permissions(), owner)
    }

    data class Owner(val user: String, val group: String)

    fun posixOf(granted: Set<HostPermission>): Set<PosixFilePermission> = granted.mapTo(LinkedHashSet()) { permission ->
        permissions.getValue(permission)
    }

    fun attributeOf(granted: Set<HostPermission>): FileAttribute<Set<PosixFilePermission>> =
        PosixFilePermissions.asFileAttribute(posixOf(granted))

    private fun kindOf(attributes: BasicFileAttributes): NodeKind {
        val kinds = listOf(
            NodeKind.SymbolicLink to attributes.isSymbolicLink,
            NodeKind.Directory to attributes.isDirectory,
            NodeKind.File to attributes.isRegularFile,
        )
        val found = kinds.firstOrNull { (_, isKind) -> isKind } ?: return NodeKind.Other
        return found.first
    }
}
