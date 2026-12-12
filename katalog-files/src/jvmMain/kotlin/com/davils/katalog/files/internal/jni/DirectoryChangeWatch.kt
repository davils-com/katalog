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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.windows.NtErrors
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

private const val BUFFER_SIZE: Int = 65_536
private const val ERROR_INVALID_HANDLE: Int = 6
private const val ERROR_OPERATION_ABORTED: Int = 995
private const val ERROR_NOTIFY_ENUM_DIR: Int = 1_022

@DavilsPlatformBinding
internal class DirectoryChangeWatch private constructor(
    private val handle: Long,
    private val root: FilePath,
    private val records: DirectoryChangeRecords,
    private val limits: WatchLimits,
) : WatchHandle {
    private val buffer = DirectBytes.allocated(BUFFER_SIZE)
    private val closed: Set<Int> = setOf(ERROR_INVALID_HANDLE, ERROR_OPERATION_ABORTED)

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> {
        val timeout = timeoutMillis.coerceIn(minimumValue = 0, maximumValue = Int.MAX_VALUE.toLong()).toInt()
        val read = DirectoryWatchNative.read(
            handle = handle,
            buffer = buffer,
            length = BUFFER_SIZE,
            timeoutMillis = timeout,
        )
        val code = NtErrors.codeOf(read)
        val overflow = listOf(WatchEvent.Overflow(root))
        val events = records.decode(buffer, read.toInt()).takeIf { read >= 0 } ?: overflow
        val isOverflowing = events.size > limits.capacity || code == ERROR_NOTIFY_ENUM_DIR
        val failure = FileError.Closed.failed(code).takeIf { code in closed }
            ?: NtErrors.decoded(read).takeIf { read < 0 && code != ERROR_NOTIFY_ENUM_DIR }
        return failure?.map { overflow } ?: Raw.Ok(overflow.takeIf { isOverflowing } ?: events)
    }

    override fun close() {
        val _ = DirectoryWatchNative.close(handle)
    }

    companion object {
        fun opened(path: FilePath, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> {
            val text = DirectText.utf16(WindowsNames.extended(path.toString()))
            val opened = NtErrors.decoded(
                DirectoryWatchNative.open(path = text.buffer, characters = text.length, bufferBytes = BUFFER_SIZE),
            )
            return opened.map { handle ->
                DirectoryChangeWatch(
                    handle = handle,
                    root = path,
                    records = DirectoryChangeRecords(path, isRecursive),
                    limits = limits,
                )
            }
        }
    }
}
