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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.internal.log.LogNotes
import com.davils.katalog.core.internal.telemetry.FileSystemTelemetry
import com.davils.katalog.core.internal.telemetry.Operated
import com.davils.katalog.core.internal.telemetry.OperationName
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class Operations(
    private val gate: Gate,
    private val resolver: Resolver,
    private val telemetry: FileSystemTelemetry,
    private val timeSource: TimeSource.WithComparableMarks,
) {
    suspend fun <T> perform(
        path: Path,
        name: OperationName,
        operation: FileOperation,
        extra: Duration = Duration.ZERO,
        isGated: Boolean = true,
        block: suspend (Target) -> ProviderResult<T>,
    ): FileResult<T> {
        val span = telemetry.start(path.scheme, name)
        val started = timeSource.markNow()
        val result = execute(path = path, operation = operation.takeIf { isGated }, extra = extra, block = block)
        val failure = result.failureOrNull()
        val breach = failure?.takeIf { found -> found == FileFailure.ConfinementBreach }
        telemetry.concluded(
            scheme = path.scheme,
            operation = Operated(name, operation),
            failure = failure,
            elapsed = started.elapsedNow(),
            span = span,
            notes = breach?.let { gate.notesOf(path.scheme) },
        )
        return when (result) {
            is ProviderResult.Success -> FileResult.Success(result.value)
            is ProviderResult.Failure -> FileResult.Failure(path, result.failure)
        }
    }

    fun notesOf(scheme: Scheme): LogNotes? = gate.notesOf(scheme)

    suspend fun located(path: Path, operation: FileOperation?): ProviderResult<Target> {
        val refusal = gate.refusal(path, operation)
        if (refusal != null) return ProviderResult.Failure(refusal)
        return resolver.locate(path)
    }

    suspend fun <T> within(
        target: Target,
        extra: Duration,
        block: suspend (Target) -> ProviderResult<T>,
    ): ProviderResult<T> {
        try {
            return when (extra == Duration.ZERO) {
                true -> target.resilience.call { block(target) }
                false -> target.resilience.callWithin(extra) { block(target) }
            }
        } finally {
            withContext(NonCancellable) { target.lease?.release() }
        }
    }

    private suspend fun <T> execute(
        path: Path,
        operation: FileOperation?,
        extra: Duration,
        block: suspend (Target) -> ProviderResult<T>,
    ): ProviderResult<T> = when (val located = located(path, operation)) {
        is ProviderResult.Success -> within(located.value, extra, block)
        is ProviderResult.Failure -> located
    }
}

internal inline fun <reified P : FileProvider, T> Target.capable(
    operation: FileOperation,
    block: (P) -> ProviderResult<T>,
): ProviderResult<T> {
    val capable = provider as? P ?: return unsupported(operation)
    return block(capable)
}

internal fun unsupported(operation: FileOperation): ProviderResult<Nothing> =
    ProviderResult.Failure(FileFailure.Unsupported(operation))
