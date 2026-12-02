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

package com.davils.katalog.core.internal.append

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.Path
import com.davils.kore.core.failure.contained
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.indexOf

private const val NEWLINE: Byte = 0x0A
private const val RETURN: Byte = 0x0D
private const val INITIAL_CAPACITY: Int = 256
private const val INVALID_TEXT: String = "a line is no valid UTF-8"

internal class LineSplitter(private val path: Path, private val maxLength: Int) {
    private var buffer: ByteArray = ByteArray(minOf(a = INITIAL_CAPACITY, b = maxLength + 1))
    private var length: Int = 0

    fun split(chunk: ByteString): List<FileResult<String>> = buildList {
        var start = 0
        var isStopped = false
        while (start < chunk.size && !isStopped) {
            val found = chunk.indexOf(NEWLINE, start)
            val end = found.takeIf { index -> index >= 0 } ?: chunk.size
            val exceeded = kept(chunk, start, end)
            if (exceeded != null) add(exceeded)
            if (exceeded == null && found >= 0) add(completed())
            isStopped = lastOrNull() is FileResult.Failure
            start = end + 1
        }
    }

    fun rest(): FileResult<String>? = length.takeIf { kept -> kept > 0 }?.let { completed() }

    fun reset() {
        length = 0
    }

    private fun kept(chunk: ByteString, start: Int, end: Int): FileResult.Failure? {
        val total = length + end - start
        if (total > maxLength + 1) return exceeded(total)
        if (total > buffer.size) grow(total)
        chunk.copyInto(destination = buffer, destinationOffset = length, startIndex = start, endIndex = end)
        length = total
        return null
    }

    private fun grow(total: Int) {
        val doubled = maxOf(a = total, b = buffer.size * 2)
        buffer = buffer.copyOf(minOf(a = doubled, b = maxLength + 1))
    }

    private fun completed(): FileResult<String> {
        val hasReturn = length > 0 && buffer[length - 1] == RETURN
        val end = when (hasReturn) {
            true -> length - 1
            false -> length
        }
        length = 0
        if (end > maxLength) return exceeded(end)
        val text = contained { buffer.decodeToString(startIndex = 0, endIndex = end, throwOnInvalidSequence = true) }
        return text.getOrNull()?.let { found -> FileResult.Success(found) }
            ?: FileResult.Failure(path, FileFailure.Corrupt(INVALID_TEXT))
    }

    private fun exceeded(actual: Int): FileResult.Failure {
        val failure = FileFailure.LimitExceeded(
            limit = FileLimit.LineLength,
            actual = actual.toLong(),
            allowed = maxLength.toLong(),
        )
        return FileResult.Failure(path, failure)
    }
}
