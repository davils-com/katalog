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

import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileError

private const val LINE_FEED: Byte = 0x0A
private const val CARRIAGE_RETURN: Byte = 0x0D
private const val END: Int = -1

internal class LineReader(private val handle: FileHandle, private val limit: Int, start: Long) {
    private val chunk = ByteArray(DiskLimits.COPY_BUFFER_SIZE)
    private var pending = ByteArray(DiskLimits.COPY_BUFFER_SIZE)
    private var count: Int = 0
    private var isEnd: Boolean = false

    var position: Long = start
        private set

    fun next(isFinal: Boolean): Raw<String?> {
        var outcome: Raw<String?>? = null
        while (outcome == null) outcome = attempted(isFinal)
        return outcome
    }

    fun restarted(start: Long) {
        position = start
        count = 0
        isEnd = false
    }

    private fun attempted(isFinal: Boolean): Raw<String?>? {
        val index = (0 until count).firstOrNull { at -> pending[at] == LINE_FEED || pending[at] == CARRIAGE_RETURN }
        val isOpenPair = index != null && pending[index] == CARRIAGE_RETURN && index == count - 1 && !isEnd
        val line = index?.takeUnless { isOpenPair }
        if (line != null) return lineAt(line)
        val isOverlong = count > limit + 1
        return FileError.LimitExceeded.failed().takeIf { isOverlong } ?: endOrFilled(isFinal)
    }

    private fun endOrFilled(isFinal: Boolean): Raw<String?>? = when (isEnd) {
        true -> rest(isFinal)
        false -> filled()
    }

    private fun lineAt(index: Int): Raw<String?> {
        if (index > limit) return FileError.LimitExceeded.failed()
        val isPair = pending[index] == CARRIAGE_RETURN && index + 1 < count && pending[index + 1] == LINE_FEED
        val consumed = index + (2.takeIf { isPair } ?: 1)
        val line = pending.copyOf(index)
        pending.copyInto(destination = pending, destinationOffset = 0, startIndex = consumed, endIndex = count)
        count -= consumed
        return Texts.decoded(line)
    }

    private fun rest(isFinal: Boolean): Raw<String?> {
        isEnd = false
        val isNothing = !isFinal || count == 0
        if (isNothing) return Raw.Ok(null)
        val line = pending.copyOf(count)
        count = 0
        return FileError.LimitExceeded.failed().takeIf { line.size > limit } ?: Texts.decoded(line)
    }

    private fun filled(): Raw<String?>? {
        val read = handle.read(position = position, target = chunk, offset = 0, length = chunk.size)
        val failure = read as? Raw.Failed
        if (failure != null) return failure
        val found = read.valueOrNull() ?: END
        isEnd = found == END || found == 0
        if (found > 0) appended(found)
        return null
    }

    private fun appended(found: Int) {
        if (count + found > pending.size) pending = pending.copyOf(maxOf(a = pending.size * 2, b = count + found))
        chunk.copyInto(destination = pending, destinationOffset = count, startIndex = 0, endIndex = found)
        count += found
        position += found
    }
}
