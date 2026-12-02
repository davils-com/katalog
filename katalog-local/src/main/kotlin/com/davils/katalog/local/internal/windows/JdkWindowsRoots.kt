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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.local.internal.windows

import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.toNioPath
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.posix.JdkFailures
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryFlag
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.FileAttribute
import java.nio.file.attribute.UserPrincipal

private const val ACL_ATTRIBUTE: String = "acl:acl"
private const val SYSTEM: String = "SYSTEM"
private const val USER_NAME: String = "user.name"

@DavilsPlatformBinding
internal object JdkWindowsRoots {
    fun create(path: HostPath, isOwnerOnly: Boolean): HostResult<Unit> = JdkFailures.attempted {
        val target = path.toNioPath()
        if (!isOwnerOnly) Files.createDirectories(target)
        if (isOwnerOnly) Files.createDirectories(target, ownerOnly())
    }

    private fun ownerOnly(): FileAttribute<List<AclEntry>> {
        val lookup = FileSystems.getDefault().userPrincipalLookupService
        val owner = lookup.lookupPrincipalByName(System.getProperty(USER_NAME))
        val system = lookup.lookupPrincipalByName(SYSTEM)
        val entries = listOf(entryOf(owner), entryOf(system))
        return object : FileAttribute<List<AclEntry>> {
            override fun name(): String = ACL_ATTRIBUTE

            override fun value(): List<AclEntry> = entries
        }
    }

    private fun entryOf(principal: UserPrincipal): AclEntry {
        val builder = AclEntry.newBuilder()
        builder.setType(AclEntryType.ALLOW)
        builder.setPrincipal(principal)
        builder.setPermissions(AclEntryPermission.entries.toSet())
        builder.setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
        return builder.build()
    }
}
