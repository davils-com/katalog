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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.DosAttribute
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.PosixPermission
import com.davils.katalog.files.internal.disk.FileTimes
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.DosFileAttributes
import java.nio.file.attribute.FileAttribute
import java.nio.file.attribute.FileTime
import java.nio.file.attribute.PosixFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import kotlin.time.Instant

internal object JdkAttributes {
    private val permissions: Map<PosixPermission, PosixFilePermission> = mapOf(
        PosixPermission.OwnerRead to PosixFilePermission.OWNER_READ,
        PosixPermission.OwnerWrite to PosixFilePermission.OWNER_WRITE,
        PosixPermission.OwnerExecute to PosixFilePermission.OWNER_EXECUTE,
        PosixPermission.GroupRead to PosixFilePermission.GROUP_READ,
        PosixPermission.GroupWrite to PosixFilePermission.GROUP_WRITE,
        PosixPermission.GroupExecute to PosixFilePermission.GROUP_EXECUTE,
        PosixPermission.OthersRead to PosixFilePermission.OTHERS_READ,
        PosixPermission.OthersWrite to PosixFilePermission.OTHERS_WRITE,
        PosixPermission.OthersExecute to PosixFilePermission.OTHERS_EXECUTE,
    )

    val dosNames: Map<DosAttribute, String> = mapOf(
        DosAttribute.ReadOnly to "dos:readonly",
        DosAttribute.Hidden to "dos:hidden",
        DosAttribute.System to "dos:system",
        DosAttribute.Archive to "dos:archive",
    )

    fun of(attributes: BasicFileAttributes): FileAttributes {
        val posix = attributes as? PosixFileAttributes
        val dos = attributes as? DosFileAttributes
        return FileAttributes(
            type = typeOf(attributes),
            size = attributes.size(),
            times = FileTimes(
                lastModified = instantOf(attributes.lastModifiedTime()),
                lastAccess = instantOf(attributes.lastAccessTime()),
                creation = instantOf(attributes.creationTime()),
            ),
            key = attributes.fileKey()?.let { found -> FileKey(found.toString()) },
            permissions = posix?.let { found -> permissionsOf(found.permissions()) },
            owner = posix?.owner()?.name,
            group = posix?.group()?.name,
            dosAttributes = dos?.let(::dosOf),
            linkCount = null,
        )
    }

    fun nioOf(granted: Set<PosixPermission>): Set<PosixFilePermission> =
        granted.mapTo(LinkedHashSet()) { permission -> permissions.getValue(permission) }

    fun attributeOf(granted: Set<PosixPermission>?): Array<FileAttribute<*>> {
        val asked = granted ?: return emptyArray()
        return arrayOf(PosixFilePermissions.asFileAttribute(nioOf(asked)))
    }

    fun timeOf(instant: Instant?): FileTime? {
        val found = instant ?: return null
        val seconds = java.time.Instant.ofEpochSecond(found.epochSeconds, found.nanosecondsOfSecond.toLong())
        return FileTime.from(seconds)
    }

    private fun instantOf(time: FileTime): Instant {
        val instant = time.toInstant()
        return Instant.fromEpochSeconds(instant.epochSecond, instant.nano)
    }

    private fun permissionsOf(granted: Set<PosixFilePermission>): Set<PosixPermission> =
        permissions.filterValues { permission -> permission in granted }.keys

    private fun dosOf(attributes: DosFileAttributes): Set<DosAttribute> = buildSet {
        if (attributes.isReadOnly) add(DosAttribute.ReadOnly)
        if (attributes.isHidden) add(DosAttribute.Hidden)
        if (attributes.isSystem) add(DosAttribute.System)
        if (attributes.isArchive) add(DosAttribute.Archive)
    }

    private fun typeOf(attributes: BasicFileAttributes): FileType {
        val types = listOf(
            FileType.SymbolicLink to attributes.isSymbolicLink,
            FileType.Directory to attributes.isDirectory,
            FileType.RegularFile to attributes.isRegularFile,
        )
        val found = types.firstOrNull { [_, isType] -> isType } ?: return FileType.Other
        return found.first
    }
}
