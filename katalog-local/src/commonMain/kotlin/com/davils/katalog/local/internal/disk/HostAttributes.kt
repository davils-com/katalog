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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.files.DiskFile
import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.Permissions
import com.davils.katalog.files.permissions
import com.davils.katalog.files.setPermissions
import com.davils.katalog.files.setReadOnly
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

@DavilsPlatformBinding
internal object HostAttributes {
    fun permissionsOf(info: FileInfo): FilePermissions {
        val posix = info.permissions?.mode ?: return windowsPermissionsOf(info)
        return FilePermissions.posix(posix)
    }

    fun ownerOf(info: FileInfo): FileOwner {
        val user = info.owner ?: throw Refused(FileFailure.Unsupported(FileOperation.Read))
        return FileOwner(user, info.group)
    }

    suspend fun kept(staged: DiskFile, kept: Permissions?, mode: Int) {
        if (staged.disk.capabilities.hasPosixAttributes) staged.setPermissions(kept ?: permissions(mode))
    }

    suspend fun granted(file: DiskFile, mode: Int, isReadOnly: Boolean) {
        if (file.disk.capabilities.hasPosixAttributes) file.setPermissions(permissions(mode))
        if (!file.disk.capabilities.hasPosixAttributes) file.setReadOnly(isReadOnly)
    }

    private fun windowsPermissionsOf(info: FileInfo): FilePermissions {
        val isReadOnly = DosAttribute.ReadOnly in info.dosAttributes.orEmpty()
        return ProviderConversions.windowsPermissionsOf(isReadOnly, isDirectory = info.isDirectory)
    }
}
