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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.katalog.core.internal.append

import com.davils.katalog.core.append.AppenderConfiguration
import com.davils.katalog.core.append.FlushPolicy
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.map
import com.davils.katalog.core.internal.runtime.Appends
import com.davils.katalog.core.internal.runtime.AttachedMount
import com.davils.katalog.core.internal.telemetry.OperationName
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.failureOrNull
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.core.provider.getOrNull
import com.davils.katalog.core.provider.map
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.buildByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val CLOSED: String = "the appender was closed"
private const val NEWLINE: Byte = 0x0A

internal class AppendSession(
    val path: Path,
    val configuration: AppenderConfiguration,
    private val mount: AttachedMount,
    private val appends: Appends,
    private val file: AppendTarget,
) {
    private val mutex: Mutex = Mutex()
    private val channel: AtomicReference<AppendChannel?> = AtomicReference(file.opened)
    private val closed: AtomicBoolean = AtomicBoolean(false)
    private var pending: Job? = null
    private var isDirty: Boolean = false

    val size: Long get() = channel.load()?.size ?: 0L

    val isClosed: Boolean get() = closed.load()

    fun isOn(attached: AttachedMount): Boolean = mount === attached

    suspend fun appendLine(line: String): FileResult<Unit> {
        require(LineText.isLine(line)) {
            "A line must not hold a line break, another control character or a lone surrogate"
        }
        val encoded = line.encodeToByteString()
        val allowed = mount.limits.maxLineLength
        if (encoded.size > allowed) {
            val failure = FileFailure.LimitExceeded(
                limit = FileLimit.LineLength,
                actual = encoded.size.toLong(),
                allowed = allowed.toLong(),
            )
            return FileResult.Failure(path, failure)
        }
        val bytes = buildByteString {
            append(encoded)
            append(NEWLINE)
        }
        return append(bytes)
    }

    suspend fun append(bytes: ByteString): FileResult<Unit> = mutex.withLock {
        refusal() ?: rotatedFor(bytes.size) ?: appended(bytes)
    }

    suspend fun flush(): FileResult<Unit> = mutex.withLock {
        refusal() ?: flushed()
    }

    suspend fun close(): FileResult<Unit> = withContext(NonCancellable) {
        mutex.withLock {
            when (closed.compareAndSet(expectedValue = false, newValue = true)) {
                true -> released()
                false -> FileResult.Success(Unit)
            }
        }
    }

    override fun toString(): String = "Appender(${SafeText.quoted(path.toString())}, size=$size, isClosed=$isClosed)"

    private fun refusal(): FileResult.Failure? =
        FileResult.Failure(path, FileFailure.Unavailable(CLOSED)).takeIf { closed.load() }

    private suspend fun rotatedFor(adding: Int): FileResult.Failure? {
        val rotating = file.rotating?.takeIf { found -> size > 0L && size + adding > found.rotation.maxSize }
            ?: return null
        return rotated(rotating) as? FileResult.Failure
    }

    private suspend fun appended(bytes: ByteString): FileResult<Unit> {
        val appended = appends.operations.perform(
            path = path,
            name = OperationName.Append,
            operation = FileOperation.Write,
            isGated = false,
        ) {
            current().flatMap { open -> grown(open, bytes) }
        }
        if (appended is FileResult.Success) {
            appends.telemetry.appended(path.scheme, bytes.size.toLong())
            dirtied()
        }
        return appended
    }

    private suspend fun grown(open: AppendChannel, bytes: ByteString): ProviderResult<Unit> {
        val allowed = mount.limits.maxFileSize
        val total = open.size + bytes.size
        val exceeded = FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = total, allowed = allowed)
        if (total > allowed) return ProviderResult.Failure(exceeded)
        return open.append(bytes).flatMap { flushedAfterAppend(open) }
    }

    private suspend fun flushedAfterAppend(open: AppendChannel): ProviderResult<Unit> = when (configuration.flush) {
        FlushPolicy.EachAppend -> open.flush()
        FlushPolicy.OnClose, is FlushPolicy.Every -> ProviderResult.Success(Unit)
    }

    private fun dirtied() {
        val policy = configuration.flush
        isDirty = policy != FlushPolicy.EachAppend
        val every = policy as? FlushPolicy.Every
        if (every == null || pending != null) return
        pending = appends.scope.launch {
            delay(every.interval)
            timedFlush()
        }
    }

    private suspend fun timedFlush() {
        mutex.withLock {
            pending = null
            if (isDirty) flushed()
        }
    }

    private suspend fun flushed(): FileResult<Unit> {
        val flushed = appends.operations.perform(
            path = path,
            name = OperationName.Flush,
            operation = FileOperation.Write,
            isGated = false,
        ) {
            val written = current().flatMap { open -> open.flush() }
            written.flatMap { file.provider.attributes(path.outer) }
        }
        if (flushed is FileResult.Success) {
            isDirty = false
            appends.changes.written(path, flushed.value)
        }
        return flushed.map { }
    }

    private suspend fun current(): ProviderResult<AppendChannel> =
        channel.load()?.let { open -> ProviderResult.Success(open) } ?: reopened()

    private suspend fun reopened(): ProviderResult<AppendChannel> =
        file.provider.openAppend(path.outer).map { reopened -> reopened.also { found -> channel.store(found) } }

    private suspend fun rotated(rotating: Rotating): FileResult<Unit> {
        closedChannel()
        val names = LineText.rotated(path, rotating.rotation.keep)
        val shifts = Shifts(appends.changes)
        val rotated = appends.operations.perform(
            path = path,
            name = OperationName.Rotate,
            operation = FileOperation.Move,
            isGated = false,
        ) {
            val shifted = shifts.shift(rotating.provider, file.provider, names)
            shifted.flatMap { reopened() }.map { }
        }
        shifts.record()
        if (rotated is FileResult.Success) appends.telemetry.rotated(path.scheme)
        return rotated
    }

    private suspend fun closedChannel(): ProviderResult<Unit> {
        pending?.cancel()
        pending = null
        isDirty = false
        val open = channel.exchange(null) ?: return ProviderResult.Success(Unit)
        return mount.resilience.timed { open.close() }
    }

    private suspend fun released(): FileResult<Unit> {
        appends.forget(this)
        val closing = closedChannel()
        val attributes = mount.resilience.timed { file.provider.attributes(path.outer) }
        attributes.getOrNull()?.let { found -> appends.changes.written(path, found) }
        return closing.failureOrNull()?.let { failure -> FileResult.Failure(path, failure) } ?: FileResult.Success(Unit)
    }
}
