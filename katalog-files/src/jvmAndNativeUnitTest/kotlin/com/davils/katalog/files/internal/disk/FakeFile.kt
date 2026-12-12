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

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError

private const val END: Int = -1

internal class FakeFile(
    private val content: ByteArray = ByteArray(0),
    private val reportedSize: Long = content.size.toLong(),
    private val readError: FileError? = null,
    private val writeOutcome: Raw<Int>? = null,
    private val found: Raw<FileAttributes> = Raw.Ok(attributesOf()),
    private val lock: Raw<LockHandle?> = Raw.Ok(null),
) : FileHandle {
    override fun read(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> =
        readError?.failed() ?: copied(position = position, target = target, offset = offset, length = length)

    override fun write(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        writeOutcome ?: Raw.Ok(length)

    override fun append(source: ByteArray, offset: Int, length: Int): Raw<Int> = writeOutcome ?: Raw.Ok(length)

    override fun size(): Raw<Long> = Raw.Ok(reportedSize)

    override fun truncate(size: Long): Raw<Unit> = done

    override fun sync(isMetadata: Boolean): Raw<Unit> = done

    override fun attributes(): Raw<FileAttributes> = found

    override fun tryLock(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?> = lock

    override fun close() = Unit

    private fun copied(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> {
        val available = content.size - position
        if (available <= 0) return Raw.Ok(END)
        val count = minOf(a = length.toLong(), b = available).toInt()
        val start = position.toInt()
        content.copyInto(destination = target, destinationOffset = offset, startIndex = start, endIndex = start + count)
        return Raw.Ok(count)
    }
}
