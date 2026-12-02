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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.flatMap
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostReader
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.StagedWrite
import com.davils.katalog.local.internal.host.failureOrNull
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.host.then
import com.davils.katalog.local.internal.host.use
import com.davils.katalog.local.internal.host.valueOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.io.bytestring.ByteString
import java.nio.ByteBuffer
import kotlin.coroutines.CoroutineContext

private const val COPY_CHUNK: Int = 64 * 1_024

internal object LocalWrites {
    private val done: ProviderResult<Unit> = ProviderResult.Success(Unit)

    fun directories(host: LocalHost, names: List<String>): ProviderResult<Unit> =
        (1..names.size).fold(done) { result, depth -> result.flatMap { directoryAt(host, names.take(depth)) } }

    fun attributes(host: LocalHost, names: List<String>, operation: FileOperation): ProviderResult<FileAttributes> =
        when (val stat = host.stat(names, followsLinks = false)) {
            is HostResult.Ok -> ProviderResult.Success(attributesOf(host, names, stat.value))
            is HostResult.Failed -> ProviderFailures.failed(ProviderFailures.of(stat.failure, operation))
        }

    fun attributesOf(host: LocalHost, names: List<String>, node: NodeAttributes): FileAttributes {
        val link = names.takeIf { node.kind == NodeKind.SymbolicLink }
        val target = link?.let { linked -> host.readLink(linked).valueOrNull() }
        return ProviderConversions.attributesOf(node = node, name = names.lastOrNull(), linkTarget = target)
    }

    fun appender(host: LocalHost, names: List<String>, context: CoroutineContext): ProviderResult<AppendChannel> =
        when (val opened = host.openAppender(names)) {
            is HostResult.Ok -> ProviderResult.Success(LocalAppendChannel(opened.value, context))

            is HostResult.Failed -> ProviderFailures.failed(
                ProviderFailures.kinded(
                    host = host,
                    names = names,
                    failure = opened.failure,
                    operation = FileOperation.Write,
                    expected = FileKind.File,
                ),
            )
        }

    suspend fun write(
        host: LocalHost,
        names: List<String>,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<Unit> {
        val existing = host.stat(names, followsLinks = false)
        val refusal = refusalOf(existing.valueOrNull(), existing.failureOrNull(), mode)
        if (refusal != null) return ProviderFailures.failed(refusal)
        return when (mode) {
            WriteMode.Replace -> staged(host = host, names = names, kept = null, chunks = chunks, maxSize = maxSize)

            WriteMode.Append -> staged(
                host = host,
                names = names,
                kept = existing.valueOrNull(),
                chunks = chunks,
                maxSize = maxSize,
            )

            WriteMode.CreateNew -> staged(
                host = host,
                names = names,
                kept = null,
                chunks = chunks,
                maxSize = maxSize,
                isNew = true,
            )
        }
    }

    private fun directoryAt(host: LocalHost, names: List<String>): ProviderResult<Unit> {
        val existing = host.stat(names, followsLinks = true)
        val created = existing.takeIf { existing.failureOrNull() != HostFailure.NotFound }
            ?: createdAt(host, names)
        return when (created) {
            is HostResult.Ok -> directoryKind(created.value.kind)
            is HostResult.Failed -> ProviderFailures.failed(ProviderFailures.of(created.failure, FileOperation.Create))
        }
    }

    private fun createdAt(host: LocalHost, names: List<String>): HostResult<NodeAttributes> {
        val created = host.createDirectory(names)
        val isRaced = created.failureOrNull() == HostFailure.AlreadyExists
        val failure = created.failureOrNull()?.takeIf { !isRaced }
        if (failure != null) return HostResult.Failed(failure)
        return host.stat(names, followsLinks = true)
    }

    private fun directoryKind(kind: NodeKind): ProviderResult<Unit> {
        if (kind == NodeKind.Directory) return done
        return ProviderFailures.failed(
            FileFailure.WrongKind(expected = FileKind.Directory, actual = ProviderConversions.kindOf(kind)),
        )
    }

    private fun refusalOf(existing: NodeAttributes?, failure: HostFailure?, mode: WriteMode): FileFailure? {
        val kind = existing?.kind
        val isMissing = failure == HostFailure.NotFound
        return failure?.takeIf { !isMissing }?.let { cause -> ProviderFailures.of(cause, FileOperation.Write) }
            ?: kind?.takeIf { it != NodeKind.File }?.let { found ->
                FileFailure.WrongKind(expected = FileKind.File, actual = ProviderConversions.kindOf(found))
            }
            ?: FileFailure.AlreadyExists.takeIf { kind != null && mode == WriteMode.CreateNew }
    }

    private suspend fun staged(
        host: LocalHost,
        names: List<String>,
        kept: NodeAttributes?,
        chunks: Flow<ByteString>,
        maxSize: Long,
        isNew: Boolean = false,
    ): ProviderResult<Unit> = when (val opened = host.stage(names, maxSize, isNew)) {
        is HostResult.Ok -> opened.value.use { staged ->
            val copied = kept?.let { old ->
                copied(
                    host = host,
                    names = names,
                    old = old,
                    staged = staged,
                    maxSize = maxSize,
                )
            } ?: done
            val written = copied.flatMap { collected(staged, chunks, maxSize) }
            written.flatMap { ProviderFailures.resultOf(staged.commit(), FileOperation.Write) }
        }

        is HostResult.Failed -> ProviderFailures.failed(ProviderFailures.of(opened.failure, FileOperation.Write))
    }

    private fun copied(
        host: LocalHost,
        names: List<String>,
        old: NodeAttributes,
        staged: StagedWrite,
        maxSize: Long,
    ): ProviderResult<Unit> {
        if (old.size > maxSize) return ProviderFailures.failed(tooLarge(old.size, maxSize))
        return when (val reader = host.openReader(names)) {
            is HostResult.Ok -> reader.value.use { opened ->
                ProviderFailures.resultOf(
                    copiedFrom(opened, staged),
                    FileOperation.Write,
                )
            }

            is HostResult.Failed -> ProviderFailures.failed(ProviderFailures.of(reader.failure, FileOperation.Write))
        }
    }

    private tailrec fun copiedFrom(reader: HostReader, staged: StagedWrite): HostResult<Unit> {
        val buffer = ByteBuffer.allocate(COPY_CHUNK)
        val step = reader.read(staged.size, buffer).then { count -> appended(staged, buffer, count) }
        if (step.valueOrNull() != true) return step.map {}
        return copiedFrom(reader, staged)
    }

    private fun appended(staged: StagedWrite, buffer: ByteBuffer, count: Int): HostResult<Boolean> {
        if (count < 0) return HostResult.Ok(false)
        return staged.write(buffer.flip()).map { true }
    }

    private suspend fun collected(staged: StagedWrite, chunks: Flow<ByteString>, maxSize: Long): ProviderResult<Unit> {
        var refusal: FileFailure? = null
        val accepted = chunks.takeWhile { chunk ->
            refusal = chunkRefusal(staged, chunk, maxSize)
            refusal == null
        }
        accepted.collect()
        return refusal?.let { found -> ProviderFailures.failed(found) } ?: done
    }

    private fun chunkRefusal(staged: StagedWrite, chunk: ByteString, maxSize: Long): FileFailure? {
        val failure = staged.write(chunk.toByteArray()).failureOrNull() ?: return null
        val attempted = staged.size + chunk.size
        return tooLarge(attempted, maxSize).takeIf { failure == HostFailure.TooLarge }
            ?: FileFailure
                .LimitExceeded(limit = FileLimit.StorageSpace, actual = attempted, allowed = staged.size)
                .takeIf { failure == HostFailure.NoSpace }
            ?: ProviderFailures.of(failure, FileOperation.Write)
    }

    private fun tooLarge(actual: Long, maxSize: Long): FileFailure =
        FileFailure.LimitExceeded(limit = FileLimit.FileSize, actual = actual, allowed = maxSize)
}
