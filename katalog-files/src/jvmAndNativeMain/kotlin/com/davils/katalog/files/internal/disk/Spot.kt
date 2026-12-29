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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.DiskFile
import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.DiskLink
import com.davils.katalog.files.Entry
import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileOperation
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileType
import kotlinx.coroutines.withContext

internal class Spot(val disk: Disk, val path: FilePath, val target: FilePath, val locator: Locator) {
    val limits: DiskLimits get() = disk.configuration.limits

    val backend: FileBackend get() = disk.backend

    val isFollowingReads: Boolean get() = !locator.isConfined

    fun child(relative: FilePath): Spot =
        Spot(disk = disk, path = path.resolve(relative), target = target.resolve(relative), locator = locator)

    fun child(relative: String): Spot = child(FilePath.parse(relative, path.style))

    fun parent(): Spot? = path.parent?.let { above ->
        val within = target.parent ?: FilePath.parse(text = "", style = path.style)
        Spot(disk = disk, path = above, target = within, locator = locator)
    }

    fun renamed(name: String): Raw<Spot> {
        val isName = FilePath.problemOfName(name, path.style) == null && path.name != null
        if (!isName) return FileError.InvalidPath.failed()
        val sibling = path.resolveSibling(FilePath.parse(name, path.style))
        return Raw.Ok(Spot(disk = disk, path = sibling, target = siblingOf(name), locator = locator))
    }

    suspend fun renamedTo(name: String): Spot = run(FileOperation.Move) {
        renamed(name).then { target -> Inspections.renamed(this, target, isReplacing = false).map { target } }
    }

    fun <T> located(action: (DirectoryHandle, String) -> Raw<T>): Raw<T> = locator.located(target, action)

    fun <T> inspected(action: (DirectoryHandle, String) -> Raw<T>): Raw<T> = locator.inspected(target, action)

    fun <T> directory(action: (DirectoryHandle) -> Raw<T>): Raw<T> = locator.directoryAt(target, action)

    fun absolute(): Raw<FilePath> = disk.locator.absoluteOf(path)

    fun typed(attributes: FileAttributes): Entry = when (attributes.type) {
        FileType.Directory -> DiskDirectory(this)
        FileType.SymbolicLink -> DiskLink(this)
        FileType.RegularFile, FileType.Other -> DiskFile(this)
    }

    suspend fun <T> run(operation: FileOperation, block: () -> Raw<T>): T =
        withContext(disk.configuration.context) { block() }.orThrow(path, operation)

    override fun equals(other: Any?): Boolean =
        other is Spot && disk === other.disk && path == other.path && locator === other.locator

    override fun hashCode(): Int = 31 * (31 * path.hashCode() + disk.hashCode()) + locator.hashCode()

    private fun siblingOf(name: String): FilePath {
        val within = target.parent ?: FilePath.parse(text = "", style = path.style)
        return within.resolve(name)
    }
}
