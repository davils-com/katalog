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

import com.davils.katalog.web.WebLimits
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withContext

internal object OpfsTransfers {
    suspend fun write(
        file: OpfsFile,
        chunks: Flow<ByteArray>,
        maxBytes: Long,
        keepExistingData: Boolean,
        startPosition: Long? = null,
    ): TransferOutcome {
        val opened = file.openWritable(keepExistingData)
        val writable = opened.valueOrNull() ?: return TransferOutcome(bytes = 0, failure = opened.failureOrNull())
        var isCommitted = false
        try {
            val outcome = writeChunks(writable = writable, chunks = chunks, maxBytes = maxBytes, start = startPosition)
            val committed = outcome.takeIf { outcome.failure != null }
                ?: outcome.copy(failure = writable.close().failureOrNull())
            isCommitted = committed.failure == null
            return committed
        } finally {
            if (!isCommitted) withContext(NonCancellable) { writable.abort() }
        }
    }

    suspend fun copy(source: OpfsFile, target: OpfsFile): BrowserResult<Unit> = source.facts().then { facts ->
        target.openWritable(keepExistingData = false).then { writable ->
            copyInto(source = source, facts = facts, writable = writable)
        }
    }

    suspend fun readAll(file: OpfsFile, maxBytes: Int): BrowserResult<ByteArray> = file.facts().then { facts ->
        when (facts.size > maxBytes) {
            true -> BrowserResult.Failed(BrowserFailure.TooLarge)
            false -> readRange(file = file, offset = 0, length = facts.size.toInt())
        }
    }

    suspend fun readRange(file: OpfsFile, offset: Long, length: Int): BrowserResult<ByteArray> {
        val reading = RangeReading(length)
        while (reading.isOpen) {
            val wanted = minOf(a = length - reading.filled, b = WebLimits.MAX_TRANSFER_CHUNK)
            reading.take(chunk = file.read(offset = offset + reading.filled, length = wanted), wanted = wanted)
        }
        return reading.result()
    }

    private suspend fun copyInto(source: OpfsFile, facts: OpfsFileFacts, writable: OpfsWritable): BrowserResult<Unit> {
        var isCommitted = false
        try {
            val copied = copyChunks(source = source, facts = facts, writable = writable).then { writable.close() }
            isCommitted = copied is BrowserResult.Ok
            return copied
        } finally {
            if (!isCommitted) withContext(NonCancellable) { writable.abort() }
        }
    }

    private suspend fun copyChunks(
        source: OpfsFile,
        facts: OpfsFileFacts,
        writable: OpfsWritable,
    ): BrowserResult<Unit> {
        var position = 0L
        var failure: BrowserFailure? = null
        while (failure == null && position < facts.size) {
            val wanted = minOf(a = WebLimits.MAX_TRANSFER_CHUNK.toLong(), b = facts.size - position).toInt()
            failure = when (val piece = source.read(offset = position, length = wanted)) {
                is BrowserResult.Failed -> {
                    piece.failure
                }

                is BrowserResult.Ok -> {
                    copiedPiece(
                        piece = piece.value,
                        facts = facts,
                        wanted = wanted,
                        writable = writable,
                    )
                }
            }
            position += wanted
        }
        return failure?.let { found -> BrowserResult.Failed(found) } ?: BrowserResult.Ok(Unit)
    }

    private suspend fun copiedPiece(
        piece: OpfsChunk,
        facts: OpfsFileFacts,
        wanted: Int,
        writable: OpfsWritable,
    ): BrowserFailure? {
        val isChanged = piece.facts != facts || piece.bytes.size != wanted
        return BrowserFailure.Changed.takeIf { isChanged }
            ?: writable.write(bytes = piece.bytes, position = null).failureOrNull()
    }

    private suspend fun writeChunks(
        writable: OpfsWritable,
        chunks: Flow<ByteArray>,
        maxBytes: Long,
        start: Long?,
    ): TransferOutcome {
        var written = 0L
        var failure: BrowserFailure? = null
        chunks.takeWhile { failure == null }.collect { chunk ->
            val position = start?.let { base -> base + written }
            written += chunk.size
            failure = BrowserFailure.TooLarge.takeIf { written > maxBytes }
                ?: writePieces(writable = writable, chunk = chunk, position = position)
        }
        return TransferOutcome(bytes = written, failure = failure)
    }

    private suspend fun writePieces(writable: OpfsWritable, chunk: ByteArray, position: Long?): BrowserFailure? =
        (chunk.indices step WebLimits.MAX_TRANSFER_CHUNK).firstNotNullOfOrNull { from ->
            val until = minOf(a = from + WebLimits.MAX_TRANSFER_CHUNK, b = chunk.size)
            val piece = chunk.copyOfRange(fromIndex = from, toIndex = until)
            writable.write(bytes = piece, position = position?.let { base -> base + from }).failureOrNull()
        }
}
