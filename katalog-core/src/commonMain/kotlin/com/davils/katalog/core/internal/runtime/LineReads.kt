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
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.file.failureOrNull
import com.davils.katalog.core.file.getOrNull
import com.davils.katalog.core.internal.append.LineSplitter
import com.davils.katalog.core.internal.append.LineText
import com.davils.katalog.core.path.Path
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile
import kotlin.time.Duration
import kotlin.time.Instant

internal class LineReads(private val runtime: FileSystemRuntime) {
    fun lines(path: Path): Flow<FileResult<String>> = flow {
        val splitter = splitterOf(path)
        val read = emitLines(path, ByteRange(offset = 0L, length = null), splitter)
        if (read != null) splitter.rest()?.let { rest -> emit(rest) }
    }

    fun follow(path: Path, isFromEnd: Boolean, interval: Duration): Flow<FileResult<String>> = flow {
        val splitter = splitterOf(path)
        var position: Position? = null
        var isFollowing = true
        while (isFollowing) {
            val found = runtime.mutations.stat(path)
            val stop = stopOf(path, found)
            if (stop != null) emit(stop)
            val attributes = found.getOrNull()?.takeIf { stop == null }
            if (attributes != null) {
                val start = position ?: Position.of(attributes, isFromEnd)
                position = followed(path = path, attributes = attributes, position = start, splitter = splitter)
            }
            isFollowing = stop == null && (attributes == null || position != null)
            if (isFollowing) delay(interval)
        }
    }

    private fun stopOf(path: Path, found: FileResult<FileAttributes>): FileResult.Failure? = when (found) {
        is FileResult.Success -> {
            val kind = found.value.kind
            val wrongKind = FileResult.Failure(path, FileFailure.WrongKind(expected = FileKind.File, actual = kind))
            wrongKind.takeUnless { kind == FileKind.File }
        }

        is FileResult.Failure -> {
            found.takeUnless { failure -> failure.failure == FileFailure.NotFound }
        }
    }

    private fun splitterOf(path: Path): LineSplitter = LineSplitter(path, runtime.limitsOf(path).maxLineLength)

    private suspend fun FlowCollector<FileResult<String>>.followed(
        path: Path,
        attributes: FileAttributes,
        position: Position,
        splitter: LineSplitter,
    ): Position? {
        val isReplaced = attributes.size < position.offset || position.isOtherThan(attributes)
        val current = when (isReplaced) {
            true -> drained(path, position, splitter)?.let { Position(offset = 0L, createdAt = attributes.createdAt) }
            false -> position
        }
        val hasMore = current != null && attributes.size > current.offset
        if (current == null || !hasMore) return current
        val range = ByteRange(offset = current.offset, length = attributes.size - current.offset)
        val read = emitLines(path, range, splitter)
        return read?.let { found -> Position(offset = current.offset + found, createdAt = current.createdAt) }
    }

    private suspend fun FlowCollector<FileResult<String>>.drained(
        path: Path,
        position: Position,
        splitter: LineSplitter,
    ): Unit? {
        val rotated = LineText.rotated(path, keep = 1).last()
        val attributes = runtime.mutations.stat(rotated).getOrNull()
        val isContinued = attributes != null && attributes.size >= position.offset && !position.isOtherThan(attributes)
        if (attributes != null && isContinued) {
            val range = ByteRange(offset = position.offset, length = attributes.size - position.offset)
            emitLines(rotated, range, splitter) ?: return null
            splitter.rest()?.let { rest -> emit(rest) }
        }
        splitter.reset()
        return Unit
    }

    private suspend fun FlowCollector<FileResult<String>>.emitLines(
        path: Path,
        range: ByteRange,
        splitter: LineSplitter,
    ): Long? {
        var read = 0L
        var hasFailed = false
        val lines = runtime.read(path, range).transformWhile { chunk ->
            val bytes = chunk.getOrNull()
            if (bytes != null) read += bytes.size
            val results = bytes?.let { found -> splitter.split(found) } ?: listOfNotNull(chunk.failureOrNull())
            results.forEach { result -> emit(result) }
            hasFailed = results.any { result -> result is FileResult.Failure }
            !hasFailed
        }
        emitAll(lines)
        return read.takeUnless { hasFailed }
    }

    private class Position(val offset: Long, val createdAt: Instant?) {
        fun isOtherThan(attributes: FileAttributes): Boolean = attributes.createdAt != createdAt

        companion object {
            fun of(attributes: FileAttributes, isFromEnd: Boolean): Position {
                val offset = attributes.size.takeIf { isFromEnd } ?: 0L
                return Position(offset = offset, createdAt = attributes.createdAt)
            }
        }
    }
}
