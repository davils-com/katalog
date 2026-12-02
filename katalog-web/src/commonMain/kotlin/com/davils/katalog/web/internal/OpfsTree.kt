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

package com.davils.katalog.web.internal

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.ReservedNames
import kotlin.time.Instant

internal class OpfsTree(private val backend: OpfsBackend, private val root: RelativePath) {
    suspend fun rootDirectory(): BrowserResult<OpfsDirectory> = backend.root().then { origin ->
        OpfsPaths.directoryAt(root = origin, names = root.segments, create = true)
    }

    suspend fun remainingBytes(): Long {
        val estimate = backend.estimate().valueOrNull() ?: return 0
        return (estimate.quota - estimate.usage).coerceAtLeast(0)
    }

    suspend fun parentOf(path: RelativePath, create: Boolean): BrowserResult<OpfsDirectory> =
        rootDirectory().then { directory ->
            OpfsPaths.directoryAt(root = directory, names = path.segments.dropLast(1), create = create)
        }

    suspend fun directoryAt(path: RelativePath, create: Boolean): BrowserResult<OpfsDirectory> =
        rootDirectory().then { directory -> OpfsPaths.directoryAt(root = directory, names = path.segments, create) }

    suspend fun locate(path: RelativePath): BrowserResult<Located> {
        val name = path.name ?: return rootDirectory().then { directory ->
            BrowserResult.Ok(Located.Directory(parent = null, name = "", handle = directory))
        }
        return parentOf(path, create = false).then { parent -> locatedIn(parent, name) }
    }

    suspend fun attributesOf(located: Located): BrowserResult<FileAttributes> = when (located) {
        is Located.File -> located.handle.facts().then { facts -> BrowserResult.Ok(fileAttributes(facts)) }
        is Located.Directory -> BrowserResult.Ok(DIRECTORY)
    }

    suspend fun entriesOf(directory: OpfsDirectory): BrowserResult<List<DirectoryEntry>> =
        OpfsPaths.listed(directory).then { listing ->
            val visible = listing.entries.filterNot { entry -> ReservedNames.isStaging(entry.name) }
            BrowserResult.Ok(visible.mapNotNull { entry -> entryOf(directory, entry) })
        }

    private suspend fun entryOf(directory: OpfsDirectory, entry: OpfsEntry): DirectoryEntry? {
        val attributes = when (entry.kind) {
            OpfsEntryKind.Directory -> DIRECTORY
            OpfsEntryKind.File -> fileAttributesOf(directory, entry.name)
        }
        return attributes?.let { found -> DirectoryEntry(entry.name, found) }
    }

    private suspend fun fileAttributesOf(directory: OpfsDirectory, name: String): FileAttributes? {
        val facts = directory.file(name = name, create = false).then { file -> file.facts() }
        return facts.valueOrNull()?.let(::fileAttributes)
    }

    private suspend fun locatedIn(parent: OpfsDirectory, name: String): BrowserResult<Located> =
        when (val file = parent.file(name = name, create = false)) {
            is BrowserResult.Ok -> BrowserResult.Ok(Located.File(parent = parent, name = name, handle = file.value))
            is BrowserResult.Failed -> directoryIn(parent, name, file)
        }

    private suspend fun directoryIn(
        parent: OpfsDirectory,
        name: String,
        fileFailure: BrowserResult.Failed,
    ): BrowserResult<Located> {
        if (fileFailure.failure != BrowserFailure.TypeMismatch) return fileFailure
        return parent.directory(name = name, create = false).then { directory ->
            BrowserResult.Ok(Located.Directory(parent = parent, name = name, handle = directory))
        }
    }

    internal companion object {
        val DIRECTORY: FileAttributes = FileAttributes(
            kind = FileKind.Directory,
            size = 0,
            modifiedAt = Instant.fromEpochMilliseconds(0),
        )

        fun fileAttributes(facts: OpfsFileFacts): FileAttributes = FileAttributes(
            kind = FileKind.File,
            size = facts.size,
            modifiedAt = Instant.fromEpochMilliseconds(facts.lastModified),
        )
    }
}
