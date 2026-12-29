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

import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.web.WebLimits
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.io.bytestring.ByteString

internal object OpfsReads {
    suspend fun emitRange(
        collector: FlowCollector<ProviderResult<ByteString>>,
        file: OpfsFile,
        offset: Long,
        length: Long?,
        chunkSize: Int,
    ) {
        when (val stated = file.facts()) {
            is BrowserResult.Failed -> {
                collector.emit(failureOf(stated.failure))
            }

            is BrowserResult.Ok -> {
                emitChunks(
                    collector = collector,
                    file = file,
                    facts = stated.value,
                    window = window(stated.value, offset, length),
                    chunkSize = chunkSize,
                )
            }
        }
    }

    private fun window(facts: OpfsFileFacts, offset: Long, length: Long?): LongRange {
        val start = offset.coerceIn(minimumValue = 0L, maximumValue = facts.size)
        val remaining = facts.size - start
        val end = start + (length?.coerceIn(minimumValue = 0L, maximumValue = remaining) ?: remaining)
        return start..<end
    }

    private suspend fun emitChunks(
        collector: FlowCollector<ProviderResult<ByteString>>,
        file: OpfsFile,
        facts: OpfsFileFacts,
        window: LongRange,
        chunkSize: Int,
    ) {
        var position = window.first
        var isDone = false
        val limit = minOf(a = chunkSize, b = WebLimits.MAX_TRANSFER_CHUNK).toLong()
        while (!isDone && position <= window.last) {
            val wanted = minOf(a = limit, b = window.last + 1 - position).toInt()
            val piece = file.read(offset = position, length = wanted)
            val failure = piece.failureOrNull() ?: BrowserFailure.Changed.takeIf { piece.valueOrNull()?.facts != facts }
            val bytes = piece.valueOrNull()?.run { bytes.takeIf { found -> failure == null && found.isNotEmpty() } }
            failure?.let { found -> collector.emit(failureOf(found)) }
            bytes?.let { found -> collector.emit(ProviderResult.Success(ByteString(found))) }
            position += wanted
            isDone = bytes == null || bytes.size < wanted
        }
    }

    private fun failureOf(failure: BrowserFailure): ProviderResult.Failure =
        ProviderResult.Failure(OpfsFailures.fileFailureOf(failure, FileOperation.Read))
}
