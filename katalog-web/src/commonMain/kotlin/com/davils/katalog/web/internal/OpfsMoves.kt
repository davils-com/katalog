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
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.web.WebLimits

internal class OpfsMoves(private val tree: OpfsTree) {
    suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> {
        val refusal = refusalOf(source = source, target = target)
        if (refusal != null) return ProviderResult.Failure(refusal)
        val located = OpfsFailures.provided(tree.locate(source), FileOperation.Move)
        return located.flatMap { found -> movedTo(located = found, target = target, isOverwriting = isOverwriting) }
    }

    private fun refusalOf(source: RelativePath, target: RelativePath): FileFailure? {
        val isInside = source.isEmpty || target.startsWith(source)
        val isSourceNamed = source.segments.all(OpfsNames::isValid)
        val isTargetNamed = target.segments.all(OpfsNames::isValid)
        return FileFailure.TargetInsideSource.takeIf { isInside }
            ?: FileFailure.NotFound.takeUnless { isSourceNamed }
            ?: FileFailure.Unsupported(FileOperation.Move).takeUnless { isTargetNamed }
    }

    private suspend fun movedTo(
        located: Located,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes> {
        val name = target.segments.last()
        val parent = OpfsFailures.provided(tree.parentOf(target, create = true), FileOperation.Move, FILE_IN_PATH)
        val placed = parent.flatMap { directory -> cleared(directory, target, isOverwriting) }
        val moved = placed.flatMap { directory -> relocatedResult(relocated(located, directory, name)) }
        return moved.flatMap {
            OpfsFailures.provided(tree.locate(target).then { found -> tree.attributesOf(found) }, FileOperation.Move)
        }
    }

    private suspend fun cleared(
        directory: OpfsDirectory,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<OpfsDirectory> = when (val existing = tree.locate(target)) {
        is BrowserResult.Failed -> {
            OpfsFailures.provided(existing, FileOperation.Move).takeUnless {
                existing.failure == BrowserFailure.NotFound
            } ?: ProviderResult.Success(directory)
        }

        is BrowserResult.Ok -> {
            when (isOverwriting) {
                false -> {
                    ProviderResult.Failure(FileFailure.AlreadyExists)
                }

                true -> {
                    OpfsFailures.provided(removed(existing.value), FileOperation.Move).flatMap {
                        ProviderResult.Success(directory)
                    }
                }
            }
        }
    }

    private fun relocatedResult(result: BrowserResult<Unit>): ProviderResult<Unit> {
        val isUnsupported = result.failureOrNull() == BrowserFailure.Unavailable
        return ProviderResult.Failure(FileFailure.Unsupported(FileOperation.Move)).takeIf { isUnsupported }
            ?: OpfsFailures.provided(result, FileOperation.Move)
    }

    private suspend fun relocated(located: Located, directory: OpfsDirectory, name: String): BrowserResult<Unit> {
        val native = when (located) {
            is Located.File -> located.handle.moveTo(target = directory, name = name)
            is Located.Directory -> located.handle.moveTo(target = directory, name = name)
        }
        val isMissing = native.failureOrNull() == BrowserFailure.Unavailable
        return native.takeUnless { isMissing } ?: copied(located = located, directory = directory, name = name)
    }

    private suspend fun copied(located: Located, directory: OpfsDirectory, name: String): BrowserResult<Unit> {
        val copy = when (located) {
            is Located.File -> {
                directory.file(name = name, create = true).then { target ->
                    OpfsTransfers.copy(source = located.handle, target = target)
                }
            }

            is Located.Directory -> {
                copiedTree(source = located.handle, parent = directory, name = name, depth = 1)
            }
        }
        if (copy is BrowserResult.Failed) directory.remove(name = name, recursive = true)
        return copy.then { removed(located, recursive = true) }
    }

    private suspend fun copiedTree(
        source: OpfsDirectory,
        parent: OpfsDirectory,
        name: String,
        depth: Int,
    ): BrowserResult<Unit> {
        if (depth > WebLimits.MAX_DEPTH) return BrowserResult.Failed(BrowserFailure.TooLarge)
        return parent.directory(name = name, create = true).then { target ->
            OpfsPaths.listed(source).then { listing ->
                val failure = listing.entries.firstNotNullOfOrNull { entry ->
                    copiedEntry(source = source, target = target, entry = entry, depth = depth).failureOrNull()
                }
                failure?.let { found -> BrowserResult.Failed(found) } ?: BrowserResult.Ok(Unit)
            }
        }
    }

    private suspend fun copiedEntry(
        source: OpfsDirectory,
        target: OpfsDirectory,
        entry: OpfsEntry,
        depth: Int,
    ): BrowserResult<Unit> = when (entry.kind) {
        OpfsEntryKind.File -> {
            source.file(name = entry.name, create = false).then { from ->
                target.file(name = entry.name, create = true).then { to ->
                    OpfsTransfers.copy(source = from, target = to)
                }
            }
        }

        OpfsEntryKind.Directory -> {
            source.directory(name = entry.name, create = false).then { from ->
                copiedTree(source = from, parent = target, name = entry.name, depth = depth + 1)
            }
        }
    }

    private suspend fun removed(located: Located, recursive: Boolean = false): BrowserResult<Unit> {
        val parent = when (located) {
            is Located.File -> located.parent
            is Located.Directory -> located.parent
        }
        return parent?.remove(name = located.name, recursive = recursive) ?: BrowserResult.UNAVAILABLE
    }

    private companion object {
        val FILE_IN_PATH: FileFailure = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
    }
}
