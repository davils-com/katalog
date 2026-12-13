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
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.FilePath
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.LocalProviderConfiguration
import com.davils.katalog.local.internal.disk.HostAttributes
import com.davils.katalog.local.internal.disk.Location
import com.davils.katalog.local.internal.disk.OpenResources
import com.davils.katalog.local.internal.disk.ProviderConversions
import com.davils.katalog.local.internal.disk.Refused
import com.davils.katalog.local.internal.disk.Resolver

internal class LocalChanges(
    private val directories: LocalDirectories,
    private val resources: OpenResources,
    private val configuration: LocalProviderConfiguration,
) {
    suspend fun attributes(location: Location): FileAttributes = LocalAttributes.of(location)

    suspend fun appender(resolver: Resolver, names: List<String>): LocalAppendChannel {
        if (names.isEmpty()) throw Refused(FileFailure.Unsupported(FileOperation.Write))
        directories.created(resolver, names.dropLast(1))
        val location = resolver.parentOf(names)
        location.infoOrNull()?.let { existing -> kindChecked(existing, FileKind.File) }
        val isOwnerOnly = configuration.isOwnerOnly
        val channel = location.file().open {
            append()
            create()
            if (isOwnerOnly) ownerOnly()
        }
        val opened = LocalAppendChannel(channel = channel, opened = channel.size().bytes, closed = resources::remove)
        resources.registered(channel)
        return opened
    }

    suspend fun deleted(resolver: Resolver, names: List<String>) {
        val location = resolver.parentOf(names)
        location.entry().delete()
        directories.synced(location.parent())
    }

    suspend fun moved(
        resolver: Resolver,
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean
    ): Location {
        val isInside = target.isEmpty || target.startsWith(source)
        if (isInside) throw Refused(FileFailure.TargetInsideSource)
        directories.created(resolver, target.segments.dropLast(1))
        val from = resolver.parentOf(source.segments)
        val to = resolver.parentOf(target.segments)
        val moving = from.info()
        to.infoOrNull()?.let { existing -> replaceChecked(moving, existing, isOverwriting) }
        from.entry().moveTo(to.entry()) { if (isOverwriting) overwrite() }
        directories.synced(to.parent())
        directories.synced(from.parent())
        return to
    }

    suspend fun permitted(resolver: Resolver, names: List<String>, granted: FilePermissions) {
        val location = resolver.leafOf(names)
        val found = location.info()
        if (found.isLink) throw Refused(FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.SymbolicLink))
        HostAttributes.granted(
            file = location.file(),
            mode = ProviderConversions.modeOf(granted),
            isReadOnly = granted.isReadOnly,
        )
    }

    suspend fun owner(resolver: Resolver, names: List<String>): FileOwner {
        val info = resolver.anyOf(names, isFollowingLeaf = false).info()
        return HostAttributes.ownerOf(info)
    }

    suspend fun linked(resolver: Resolver, names: List<String>, target: String): Location {
        val isUsable = target.isNotEmpty() && target.length <= LocalLimits.MAX_LINK_TARGET_LENGTH && '\u0000' !in target
        val parsed = FilePath.parseOrNull(target, resolver.root.path.style)?.takeIf { isUsable }
            ?: throw Refused(FileFailure.Unsupported(FileOperation.Create))
        directories.created(resolver, names.dropLast(1))
        val location = resolver.parentOf(names)
        location.link().create(parsed)
        directories.synced(location.parent())
        return location
    }

    suspend fun linkTarget(resolver: Resolver, names: List<String>): String {
        val location = resolver.parentOf(names)
        kindChecked(location.info(), FileKind.SymbolicLink)
        return LocalAttributes.linkTarget(location)
    }

    private fun kindChecked(info: FileInfo, expected: FileKind) {
        val actual = ProviderConversions.kindOf(info)
        if (actual != expected) throw Refused(FileFailure.WrongKind(expected = expected, actual = actual))
    }

    private fun replaceChecked(moving: FileInfo, existing: FileInfo, isOverwriting: Boolean) {
        val isDirectory = moving.isDirectory
        val ontoLink = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.SymbolicLink)
        val ontoFile = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
        val ontoDirectory = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
        val refusal = FileFailure.AlreadyExists.takeIf { !isOverwriting }
            ?: ontoLink.takeIf { existing.isLink }
            ?: ontoFile.takeIf { isDirectory && !existing.isDirectory }
            ?: ontoDirectory.takeIf { !isDirectory && existing.isDirectory }
        if (refusal != null) throw Refused(refusal)
    }
}
