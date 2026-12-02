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
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.map
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString

internal class OpfsWrites(private val tree: OpfsTree) {
    suspend fun write(path: RelativePath, request: WriteRequest): ProviderResult<FileAttributes> {
        val name = path.name ?: return ProviderResult.Failure(DIRECTORY_IN_PLACE)
        val parent = OpfsFailures.provided(tree.parentOf(path, create = true), FileOperation.Write, FILE_IN_PATH)
        return parent.flatMap { directory -> writeIn(directory = directory, name = name, request = request) }
    }

    private suspend fun writeIn(
        directory: OpfsDirectory,
        name: String,
        request: WriteRequest,
    ): ProviderResult<FileAttributes> = when (val existing = directory.file(name = name, create = false)) {
        is BrowserResult.Ok -> {
            val slot = WriteSlot(directory = directory, name = name, file = existing.value, isNew = false)
            replaced(slot, request)
        }

        is BrowserResult.Failed -> {
            created(directory = directory, name = name, failure = existing.failure, request = request)
        }
    }

    private suspend fun replaced(slot: WriteSlot, request: WriteRequest): ProviderResult<FileAttributes> =
        when (request.mode == WriteMode.CreateNew) {
            true -> ProviderResult.Failure(FileFailure.AlreadyExists)
            false -> written(slot, request)
        }

    private suspend fun created(
        directory: OpfsDirectory,
        name: String,
        failure: BrowserFailure,
        request: WriteRequest,
    ): ProviderResult<FileAttributes> {
        if (failure != BrowserFailure.NotFound) {
            return ProviderResult.Failure(OpfsFailures.failureOf(failure, FileOperation.Write, DIRECTORY_IN_PLACE))
        }
        val file = OpfsFailures.provided(directory.file(name = name, create = true), FileOperation.Write)
        return file.flatMap { created ->
            written(WriteSlot(directory = directory, name = name, file = created, isNew = true), request)
        }
    }

    private suspend fun written(slot: WriteSlot, request: WriteRequest): ProviderResult<FileAttributes> {
        val kept = when (request.isAppending) {
            true -> OpfsFailures.provided(slot.file.facts(), FileOperation.Write).map { facts -> facts.size }
            false -> ProviderResult.Success(0L)
        }
        return kept.flatMap { bytes -> transferred(slot = slot, request = request, kept = bytes) }
    }

    private suspend fun transferred(
        slot: WriteSlot,
        request: WriteRequest,
        kept: Long,
    ): ProviderResult<FileAttributes> {
        var isCommitted = false
        try {
            val outcome = OpfsTransfers.write(
                file = slot.file,
                chunks = request.chunks.map(ByteString::toByteArray),
                maxBytes = request.maxSize - kept,
                keepExistingData = request.isAppending,
                startPosition = kept.takeIf { request.isAppending },
            )
            isCommitted = outcome.failure == null
            return resultOf(slot = slot, outcome = outcome, kept = kept, maxSize = request.maxSize)
        } finally {
            if (slot.isNew && !isCommitted) {
                withContext(NonCancellable) { slot.directory.remove(name = slot.name, recursive = false) }
            }
        }
    }

    private suspend fun resultOf(
        slot: WriteSlot,
        outcome: TransferOutcome,
        kept: Long,
        maxSize: Long,
    ): ProviderResult<FileAttributes> {
        val failure = outcome.failure?.let { found ->
            writeFailureOf(failure = found, actual = kept + outcome.bytes, maxSize = maxSize)
        }
        if (failure != null) return ProviderResult.Failure(failure)
        val facts = slot.file.facts().then { committed -> BrowserResult.Ok(OpfsTree.fileAttributes(committed)) }
        return OpfsFailures.provided(facts, FileOperation.Write)
    }

    private suspend fun writeFailureOf(failure: BrowserFailure, actual: Long, maxSize: Long): FileFailure {
        if (failure == BrowserFailure.QuotaExceeded) {
            return OpfsFailures.quotaExceeded(actual = actual, allowed = tree.remainingBytes())
        }
        val tooLarge = FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = actual, allowed = maxSize)
        val specific = tooLarge.takeIf { failure == BrowserFailure.TooLarge }
            ?: UNSUPPORTED.takeIf { failure == BrowserFailure.Unavailable }
        return specific ?: OpfsFailures.fileFailureOf(failure, FileOperation.Write)
    }

    internal companion object {
        val DIRECTORY_IN_PLACE: FileFailure = FileFailure.WrongKind(
            expected = FileKind.File,
            actual = FileKind.Directory,
        )
        val FILE_IN_PATH: FileFailure = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
        val UNSUPPORTED: FileFailure = FileFailure.Unsupported(FileOperation.Write)
    }
}
