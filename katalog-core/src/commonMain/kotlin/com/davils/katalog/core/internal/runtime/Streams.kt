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

@file:OptIn(FlowPreview::class)

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.core.provider.getOrNull
import com.davils.kore.core.failure.rethrowIfFatal
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlin.coroutines.cancellation.CancellationException

internal class Streams(private val chunkSize: Int) {
    fun read(
        target: Target,
        range: ByteRange,
        budget: ByteBudget?,
        isAdmitted: Boolean,
        onChunk: (Int) -> Unit,
    ): Flow<ProviderResult<ByteString>> = flow {
        val permit = when (isAdmitted) {
            true -> target.resilience.permit()
            false -> null
        }
        try {
            val failure = permit?.failureOrNull()
            if (failure != null) emit(ProviderResult.Failure(failure))
            if (failure == null) emitChunks(target = target, range = range, budget = budget, onChunk = onChunk)
        } finally {
            withContext(NonCancellable) {
                permit?.getOrNull()?.release()
                target.lease?.release()
            }
        }
    }

    private suspend fun FlowCollector<ProviderResult<ByteString>>.emitChunks(
        target: Target,
        range: ByteRange,
        budget: ByteBudget?,
        onChunk: (Int) -> Unit,
    ) {
        val raw = flow { emitAll(target, range) }
        val timed = raw.timeout(target.resilience.timeout)
        val chunks = timed.catch { cause -> emit(ProviderResult.Failure(failureOf(cause, target))) }
        val bounded = chunks.transformWhile { result ->
            val chunk = result.getOrNull()
            val exceeded = budget?.takeIf { found -> chunk != null && !found.admits(chunk.size) }
            if (exceeded != null) emit(ProviderResult.Failure(exceeded.failure))
            if (exceeded == null) chunk?.let { found -> onChunk(found.size) }
            if (exceeded == null) emit(result)
            exceeded == null && result is ProviderResult.Success
        }
        emitAll(bounded)
    }

    private suspend fun FlowCollector<ProviderResult<ByteString>>.emitAll(target: Target, range: ByteRange) {
        val raw = target.provider.read(
            path = target.relative,
            offset = range.offset,
            length = range.length,
            chunkSize = chunkSize,
        )
        raw.collect { chunk -> emit(chunk) }
    }

    private suspend fun failureOf(cause: Throwable, target: Target): FileFailure {
        if (cause is TimeoutCancellationException) return FileFailure.TimedOut(target.resilience.timeout)
        if (cause is CancellationException && !currentCoroutineContext().isActive) throw cause
        if (cause !is CancellationException) cause.rethrowIfFatal()
        return FileFailure.Failed(cause)
    }
}
