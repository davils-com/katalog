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
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.file.failureOrNull
import com.davils.katalog.core.file.getOrNull
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.internal.telemetry.OperationName
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.MovableProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString

private const val SOURCE_CHANGED: String = "the source changed while it was moved"
private const val COPY_DIFFERS: String = "the copy does not match its source"

internal class Transfers(
    private val operations: Operations,
    private val mutations: Mutations,
    private val changes: Changes,
    private val streams: Streams,
    private val telemetry: FileSystemTelemetry,
    private val limitsOf: (Path) -> FileLimits,
) {
    suspend fun delete(path: Path, isRecursive: Boolean): FileResult<Unit> = when (isRecursive) {
        true -> mutations.stat(path, FileOperation.Delete).flatten { found -> deletedTree(path, found) }
        false -> mutations.deleteOne(path)
    }

    suspend fun copy(source: Path, target: Path, isOverwriting: Boolean): FileResult<FileAttributes> {
        val refusal = placementOf(source, target, isOverwriting)
        if (refusal != null) return refusal
        val report = Report(FileOperation.Create, limitsOf(target))
        val copied = copyNode(source = source, target = target, isOverwriting = isOverwriting, report = report)
        val rollback = Rollback.NotPossible.takeIf { isOverwriting || report.isClean } ?: rolledBack(target)
        return copied.takeIf { report.isClean } ?: FileResult.Failure(target, report.incomplete(rollback))
    }

    suspend fun move(source: Path, target: Path, isOverwriting: Boolean): FileResult<FileAttributes> {
        if (target.startsWith(source)) return FileResult.Failure(target, FileFailure.TargetInsideSource)
        return when (isNative(source, target)) {
            true -> {
                moveNatively(source, target, isOverwriting)
            }

            false -> {
                mutations.stat(source, FileOperation.Move).flatten { found ->
                    moveByCopy(source = source, target = target, isOverwriting = isOverwriting, original = found)
                }
            }
        }
    }

    private suspend fun moveNatively(source: Path, target: Path, isOverwriting: Boolean): FileResult<FileAttributes> {
        val moved = when (val placement = operations.located(target, FileOperation.Create)) {
            is ProviderResult.Success -> movedTo(source, placement.value, isOverwriting)
            is ProviderResult.Failure -> FileResult.Failure(target, placement.failure)
        }
        if (moved is FileResult.Success) changes.moved(source, target, moved.value)
        return moved
    }

    private suspend fun movedTo(source: Path, destination: Target, isOverwriting: Boolean): FileResult<FileAttributes> =
        operations.perform(source, OperationName.Move, FileOperation.Move) { located ->
            located.capable(FileOperation.Move) { provider: MovableProvider ->
                provider.move(
                    source = located.relative,
                    target = destination.relative,
                    isOverwriting = isOverwriting,
                )
            }
        }

    private suspend fun moveByCopy(
        source: Path,
        target: Path,
        isOverwriting: Boolean,
        original: FileAttributes,
    ): FileResult<FileAttributes> {
        val refusal = placementOf(source, target, isOverwriting)
        if (refusal != null) return refusal
        val report = Report(FileOperation.Move, limitsOf(target))
        val copied = copyNode(source = source, target = target, isOverwriting = isOverwriting, report = report)
        val written = copied.getOrNull()?.takeIf { report.isClean }
        val verified = written?.let { found ->
            verified(source = source, original = original, target = target, written = found, report = report)
        }
        return verified?.let { result -> sourceRemoved(source, result, report) }
            ?: FileResult.Failure(source, report.incomplete(rolledBack(target)))
    }

    private suspend fun sourceRemoved(source: Path, moved: FileAttributes, report: Report): FileResult<FileAttributes> {
        val failure = delete(source, isRecursive = true).failureOrNull()?.failure
        failure?.let { found -> report.failed(source, found) }
        val incomplete = FileResult.Failure(source, report.incomplete(Rollback.NotPossible))
        return incomplete.takeIf { failure != null } ?: FileResult.Success(moved)
    }

    private suspend fun verified(
        source: Path,
        original: FileAttributes,
        target: Path,
        written: FileAttributes,
        report: Report,
    ): FileAttributes? {
        val current = mutations.stat(source, FileOperation.Move).getOrNull()
        val isUnchanged = current != null && sameContent(original, current)
        if (!isUnchanged) report.failed(source, FileFailure.Unavailable(SOURCE_CHANGED))
        val isFaithful = original.isDirectory || written.size == original.size
        if (isUnchanged && !isFaithful) report.failed(target, FileFailure.Corrupt(COPY_DIFFERS))
        return written.takeIf { isUnchanged && isFaithful }
    }

    private suspend fun copyNode(
        source: Path,
        target: Path,
        isOverwriting: Boolean,
        report: Report,
    ): FileResult<FileAttributes> {
        val refused = report.refusal(source)
        val attributes = refused ?: mutations.stat(source)
        val copied = attributes.flatten { found ->
            copiedAs(
                kind = found.kind,
                source = source,
                target = target,
                isOverwriting = isOverwriting,
                report = report,
            )
        }
        (copied as? FileResult.Failure)?.takeIf { refused == null }?.let { failure -> report.failed(failure) }
        if (copied is FileResult.Success) report.completed()
        return copied
    }

    private suspend fun copiedAs(
        kind: FileKind,
        source: Path,
        target: Path,
        isOverwriting: Boolean,
        report: Report,
    ): FileResult<FileAttributes> = when (kind) {
        FileKind.Directory -> {
            mutations.createDirectory(target).flatten { created ->
                copyChildren(source, target, report)
                FileResult.Success(created)
            }
        }

        FileKind.File -> {
            copyFile(source = source, target = target, isOverwriting = isOverwriting, report = report)
        }

        FileKind.SymbolicLink -> {
            val link = mutations.readLink(source)
            link.flatten { found -> mutations.createSymbolicLink(target, found) }
        }

        FileKind.Other -> {
            FileResult.Failure(source, FileFailure.Unsupported(FileOperation.Read))
        }
    }

    private suspend fun copyChildren(source: Path, target: Path, report: Report) {
        val listed = mutations.list(source, FileOperation.Read)
        (listed as? FileResult.Failure)?.let { failure -> report.failed(failure) }
        val entries = listed.getOrNull().orEmpty()
        entries.forEach { entry ->
            copyNode(
                source = source.child(entry.name),
                target = target.child(entry.name),
                isOverwriting = true,
                report = report,
            )
        }
    }

    private suspend fun copyFile(
        source: Path,
        target: Path,
        isOverwriting: Boolean,
        report: Report,
    ): FileResult<FileAttributes> {
        val mode = WriteMode.Replace.takeIf { isOverwriting } ?: WriteMode.CreateNew
        val reader = SourceReader(source, report)
        val written = mutations.write(
            path = target,
            chunks = reader.chunks(),
            mode = mode,
            ifUnchanged = null,
            name = OperationName.Copy,
        )
        return reader.failure ?: written
    }

    private suspend fun deletedTree(path: Path, attributes: FileAttributes): FileResult<Unit> {
        val report = Report(FileOperation.Delete, limitsOf(path))
        deleteTree(path, attributes.isDirectory, report)
        return FileResult.Success(Unit).takeIf { report.isClean }
            ?: FileResult.Failure(path, report.incomplete(Rollback.NotPossible))
    }

    private suspend fun deleteTree(path: Path, isDirectory: Boolean, report: Report): Boolean {
        val refused = report.refusal(path)
        val isEmptied = refused == null && (!isDirectory || deleteChildren(path, report))
        val deleted = mutations.deleteOne(path).takeIf { isEmptied }
        (deleted as? FileResult.Failure)?.let { failure -> report.failed(failure) }
        if (deleted is FileResult.Success) report.completed()
        return deleted is FileResult.Success
    }

    private suspend fun deleteChildren(path: Path, report: Report): Boolean {
        val listed = mutations.list(path, FileOperation.Delete)
        (listed as? FileResult.Failure)?.let { failure -> report.failed(failure) }
        val entries = listed.getOrNull() ?: return false
        val outcomes = entries.map { entry -> deleteTree(path.child(entry.name), entry.attributes.isDirectory, report) }
        return outcomes.all { isDeleted -> isDeleted }
    }

    private suspend fun placementOf(source: Path, target: Path, isOverwriting: Boolean): FileResult.Failure? {
        if (target.startsWith(source)) return FileResult.Failure(target, FileFailure.TargetInsideSource)
        val isTaken = !isOverwriting && mutations.stat(target, FileOperation.Create) is FileResult.Success
        return FileResult.Failure(target, FileFailure.AlreadyExists).takeIf { isTaken }
    }

    private suspend fun rolledBack(target: Path): Rollback {
        val isPresent = mutations.stat(target, FileOperation.Delete) is FileResult.Success
        val removed = delete(target, isRecursive = true).takeIf { isPresent }
        return Rollback.Failed.takeIf { removed is FileResult.Failure } ?: Rollback.Completed
    }

    private fun isNative(source: Path, target: Path): Boolean =
        source.scheme == target.scheme && !source.isArchiveEntry && !target.isArchiveEntry

    private fun sameContent(original: FileAttributes, current: FileAttributes): Boolean = listOf(
        original.kind,
        original.size,
        original.modifiedAt,
    ) == listOf(current.kind, current.size, current.modifiedAt)

    private inline fun <T, R> FileResult<T>.flatten(transform: (T) -> FileResult<R>): FileResult<R> = when (this) {
        is FileResult.Success -> transform(value)
        is FileResult.Failure -> this
    }

    private inner class SourceReader(private val source: Path, private val report: Report) {
        var failure: FileResult.Failure? = null
            private set

        fun chunks(): Flow<ByteString> = flow {
            val located = operations.located(source, FileOperation.Read)
            val target = located.getOrNull()
                ?: failed((located as ProviderResult.Failure).failure)
            val budget = ByteBudget(target.mount.limits.maxFileSize)
            val chunks = streams.read(
                target = target,
                range = ByteRange(0L, null),
                budget = budget,
                isAdmitted = false,
            ) { size ->
                telemetry.read(source.scheme, size.toLong())
            }
            chunks.collect { chunk -> emit(admitted(chunk)) }
        }

        private fun admitted(chunk: ProviderResult<ByteString>): ByteString {
            val bytes = chunk.getOrNull() ?: failed((chunk as ProviderResult.Failure).failure)
            if (!report.bytes.admits(bytes.size)) failed(report.bytes.failure)
            return bytes
        }

        private fun failed(found: FileFailure): Nothing {
            failure = FileResult.Failure(source, found)
            throw ReadFailedException()
        }
    }

    private class ReadFailedException : IllegalStateException("The source of a copy could not be read")
}
