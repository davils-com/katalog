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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilesLimits

private const val END: Int = -1

internal object Transfers {
    fun copied(from: FileHandle, to: FileHandle): Raw<Unit> {
        val buffer = ByteArray(FilesLimits.COPY_BUFFER_SIZE)
        var position = 0L
        var outcome: Raw<Int> = Raw.Ok(0)
        while (isMore(outcome)) {
            val start = position
            val read = from.read(position = start, target = buffer, offset = 0, length = buffer.size)
            outcome = read.then { count -> chunk(to = to, position = start, buffer = buffer, count = count) }
            position += outcome.valueOrNull()?.coerceAtLeast(0) ?: 0
        }
        return outcome.map { }
    }

    fun written(to: FileHandle, position: Long, source: ByteArray, isAppending: Boolean): Raw<Unit> {
        var offset = 0
        var outcome: Raw<Int> = Raw.Ok(0)
        while (outcome is Raw.Ok && offset < source.size) {
            outcome = step(
                to = to,
                position = position + offset,
                source = source,
                offset = offset,
                isAppending = isAppending,
            )
            offset += outcome.valueOrNull() ?: 0
        }
        return outcome.map { }
    }

    fun readAll(from: FileHandle, limit: Int): Raw<ByteArray> = from.size().then { size ->
        readBounded(
            from,
            size,
            limit,
        )
    }

    fun mismatch(first: FileHandle, second: FileHandle): Raw<Long> {
        val left = ByteArray(FilesLimits.COPY_BUFFER_SIZE)
        val right = ByteArray(FilesLimits.COPY_BUFFER_SIZE)
        var position = 0L
        var outcome: Raw<Long?> = Raw.Ok(null)
        while (outcome is Raw.Ok && outcome.value == null) {
            outcome = compared(first = first, second = second, position = position, left = left, right = right)
            position += left.size
        }
        return outcome.map { found -> found ?: END.toLong() }
    }

    private fun compared(
        first: FileHandle,
        second: FileHandle,
        position: Long,
        left: ByteArray,
        right: ByteArray
    ): Raw<Long?> = filled(first, position, left).then { leftCount ->
        filled(
            second,
            position,
            right,
        ).map { rightCount ->
            differenceOf(
                position = position,
                left = left,
                leftCount = leftCount,
                right = right,
                rightCount = rightCount,
            )
        }
    }

    private fun differenceOf(
        position: Long,
        left: ByteArray,
        leftCount: Int,
        right: ByteArray,
        rightCount: Int
    ): Long? {
        val common = minOf(a = leftCount, b = rightCount)
        val index = (0 until common).firstOrNull { at -> left[at] != right[at] }
        val isEqualEnd = leftCount == rightCount && leftCount < left.size
        val differenceAt = index ?: common.takeIf { leftCount != rightCount }
        return differenceAt?.let { at -> position + at } ?: END.toLong().takeIf { isEqualEnd }
    }

    private fun filled(from: FileHandle, position: Long, buffer: ByteArray): Raw<Int> {
        var count = 0
        var outcome: Raw<Int> = Raw.Ok(0)
        while (outcome is Raw.Ok && outcome.value >= 0 && count < buffer.size) {
            val remaining = buffer.size - count
            outcome = from.read(position = position + count, target = buffer, offset = count, length = remaining)
            count += outcome.valueOrNull()?.coerceAtLeast(0) ?: 0
        }
        return outcome.map { count }
    }

    private fun readBounded(from: FileHandle, size: Long, limit: Int): Raw<ByteArray> {
        if (size > limit) return FileError.LimitExceeded.failed()
        val initial = size.toInt().coerceAtLeast(FilesLimits.COPY_BUFFER_SIZE)
        var buffer = ByteArray(initial.coerceAtMost(limit + 1))
        var count = 0
        var outcome: Raw<Int> = Raw.Ok(0)
        while (outcome is Raw.Ok && outcome.value >= 0 && count <= limit) {
            if (count == buffer.size) buffer = buffer.copyOf(minOf(a = buffer.size * 2L, b = limit + 1L).toInt())
            val remaining = buffer.size - count
            outcome = from.read(position = count.toLong(), target = buffer, offset = count, length = remaining)
            count += outcome.valueOrNull()?.coerceAtLeast(0) ?: 0
        }
        val isTooLarge = count > limit
        return outcome.then { FileError.LimitExceeded.failed().takeIf { isTooLarge } ?: Raw.Ok(buffer.copyOf(count)) }
    }

    private fun isMore(outcome: Raw<Int>): Boolean = outcome is Raw.Ok && outcome.value != END

    private fun chunk(to: FileHandle, position: Long, buffer: ByteArray, count: Int): Raw<Int> {
        if (count < 0) return Raw.Ok(END)
        val outcome = written(to = to, position = position, source = buffer.copyOf(count), isAppending = false)
        return outcome.map { count }
    }

    private fun step(to: FileHandle, position: Long, source: ByteArray, offset: Int, isAppending: Boolean): Raw<Int> {
        val length = source.size - offset
        val outcome = when (isAppending) {
            true -> to.append(source, offset, length)
            false -> to.write(position = position, source = source, offset = offset, length = length)
        }
        return outcome.then { count -> FileError.Failed.failed().takeIf { count <= 0 } ?: Raw.Ok(count) }
    }
}
