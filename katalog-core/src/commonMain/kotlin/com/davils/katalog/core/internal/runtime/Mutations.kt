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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileLock
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.file.FilePermissions
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.ModificationStamp
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.internal.snapshot.NodeTable
import com.davils.katalog.core.internal.snapshot.Snapshot
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.internal.telemetry.OperationName
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.core.provider.LinkProvider
import com.davils.katalog.core.provider.LockableProvider
import com.davils.katalog.core.provider.PermissionProvider
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.core.provider.getOrNull
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

internal class Mutations(
    private val operations: Operations,
    private val changes: Changes,
    private val snapshot: Snapshot,
    private val telemetry: FileSystemTelemetry,
    private val stripes: PathStripes = PathStripes(),
) {
    suspend fun stat(
        path: Path,
        operation: FileOperation = FileOperation.Read,
        isGated: Boolean = true,
    ): FileResult<FileAttributes> = operations.perform(
        path = path,
        name = OperationName.Stat,
        operation = operation,
        isGated = isGated,
    ) { target ->
        target.provider.attributes(target.relative)
    }

    suspend fun list(path: Path, operation: FileOperation, isGated: Boolean = true): FileResult<List<DirectoryEntry>> =
        operations.perform(path = path, name = OperationName.List, operation = operation, isGated = isGated) { target ->
            val listed = target.provider.list(target.relative)
            val entries = listed.getOrNull()
            val allowed = target.mount.limits.maxEntries
            val exceeded = entries?.takeIf { found -> found.size > allowed }?.let { found ->
                FileFailure.LimitExceeded(
                    limit = FileLimit.Entries,
                    actual = found.size.toLong(),
                    allowed = allowed.toLong(),
                )
            }
            exceeded?.let { failure -> ProviderResult.Failure(failure) } ?: listed
        }

    suspend fun write(
        path: Path,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        ifUnchanged: ModificationStamp?,
        name: OperationName = OperationName.Write,
    ): FileResult<FileAttributes> = stripes.withPath(path) {
        val conflict = ifUnchanged?.let { expected -> conflictOf(path, expected) }
        conflict?.let { failure ->
            FileResult.Failure(
                path,
                failure,
            )
        } ?: written(path = path, chunks = chunks, mode = mode, name = name)
    }

    suspend fun createDirectory(path: Path): FileResult<FileAttributes> = stripes.withPath(path) {
        val created = operations.perform(
            path = path,
            name = OperationName.CreateDirectory,
            operation = FileOperation.Create,
        ) { target ->
            target.capable(FileOperation.Create) { provider: WritableProvider ->
                provider.createDirectory(
                    target.relative,
                )
            }
        }
        recorded(path, created)
    }

    suspend fun deleteOne(path: Path): FileResult<Unit> = stripes.withPath(path) {
        val deleted = operations.perform(
            path = path,
            name = OperationName.Delete,
            operation = FileOperation.Delete,
        ) { target ->
            target.capable(FileOperation.Delete) { provider: WritableProvider -> provider.delete(target.relative) }
        }
        if (deleted is FileResult.Success) changes.deleted(path)
        deleted
    }

    suspend fun lock(path: Path, isShared: Boolean, timeout: Duration): FileResult<FileLock> {
        val locked = operations.perform(
            path = path,
            name = OperationName.Lock,
            operation = FileOperation.Lock,
            extra = timeout,
        ) { target ->
            target.capable(FileOperation.Lock) { provider: LockableProvider ->
                provider.lock(
                    target.relative,
                    isShared,
                    timeout,
                )
            }
        }
        return when (locked) {
            is FileResult.Success -> FileResult.Success(lockOf(path, locked.value))
            is FileResult.Failure -> locked
        }
    }

    private fun lockOf(path: Path, lock: ProviderLock): MountLock = MountLock(
        path = path,
        lock = lock,
        notes = operations.notesOf(path.scheme),
        log = telemetry.log.mounts,
    )

    suspend fun permissions(path: Path): FileResult<FilePermissions> =
        operations.perform(path = path, name = OperationName.Permissions, operation = FileOperation.Read) { target ->
            target.capable(FileOperation.Read) { provider: PermissionProvider -> provider.permissions(target.relative) }
        }

    suspend fun setPermissions(path: Path, permissions: FilePermissions): FileResult<Unit> {
        val changed = operations.perform(
            path = path,
            name = OperationName.SetPermissions,
            operation = FileOperation.Write,
        ) { target ->
            target.capable(FileOperation.Write) { provider: PermissionProvider ->
                provider.setPermissions(
                    target.relative,
                    permissions,
                )
            }
        }
        if (changed is FileResult.Success) refreshed(path)
        return changed
    }

    suspend fun owner(path: Path): FileResult<FileOwner> =
        operations.perform(path = path, name = OperationName.Owner, operation = FileOperation.Read) { target ->
            target.capable(FileOperation.Read) { provider: PermissionProvider -> provider.owner(target.relative) }
        }

    suspend fun createSymbolicLink(link: Path, target: String): FileResult<FileAttributes> {
        val length = target.length.toLong()
        val allowed = FileSystemLimits.MAX_LINK_TARGET_LENGTH.toLong()
        if (length > allowed) {
            return FileResult.Failure(
                link,
                FileFailure.LimitExceeded(limit = FileLimit.LinkTarget, actual = length, allowed = allowed),
            )
        }
        val created = operations.perform(
            path = link,
            name = OperationName.CreateLink,
            operation = FileOperation.Create,
        ) { located ->
            located.capable(FileOperation.Create) { provider: LinkProvider ->
                provider.createSymbolicLink(
                    located.relative,
                    target,
                )
            }
        }
        return recorded(link, created)
    }

    suspend fun readLink(path: Path): FileResult<String> =
        operations.perform(path = path, name = OperationName.ReadLink, operation = FileOperation.Read) { target ->
            target.capable(FileOperation.Read) { provider: LinkProvider -> provider.readLink(target.relative) }
        }

    private suspend fun written(
        path: Path,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        name: OperationName,
    ): FileResult<FileAttributes> {
        var budget: ByteBudget? = null
        val written = operations.perform(path = path, name = name, operation = FileOperation.Write) { target ->
            val limit = target.mount.limits.maxFileSize
            val counted = ByteBudget(limit).also { found -> budget = found }
            val result = attempted {
                writeTo(
                    target = target,
                    chunks = counted.counting(chunks),
                    mode = mode,
                    limit = limit,
                )
            }
            telemetry.written(path.scheme, minOf(a = counted.counted, b = limit))
            ProviderResult.Failure(counted.failure).takeIf { counted.isExceeded } ?: result.getOrThrow()
        }
        val exceeded = budget?.takeIf { found -> found.isExceeded }?.failure
        val result = exceeded?.let { failure -> FileResult.Failure(path, failure) } ?: written
        return recorded(path, result)
    }

    private suspend fun writeTo(
        target: Target,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        limit: Long,
    ): ProviderResult<FileAttributes> = target.capable(
        FileOperation.Write,
    ) { provider: WritableProvider ->
        provider.write(
            path = target.relative,
            chunks = chunks,
            mode = mode,
            maxSize = limit,
        )
    }

    private fun conflictOf(path: Path, expected: ModificationStamp): FileFailure? {
        val actual = snapshot.locked {
            val id = find(path)
            ModificationStamp(stampOf(id)).takeIf { id != NodeTable.NONE }
        }
        return FileFailure.Conflict(expected, actual).takeIf { actual != expected }
    }

    private suspend fun refreshed(path: Path) {
        val attributes = stat(path)
        if (attributes is FileResult.Success) changes.written(path, attributes.value)
    }

    private fun recorded(path: Path, result: FileResult<FileAttributes>): FileResult<FileAttributes> {
        if (result is FileResult.Success) changes.written(path, result.value)
        return result
    }
}
