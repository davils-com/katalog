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
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.WatchEvent
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.jdk.JdkFailures
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

private const val BUFFER_SIZE: Int = 262_144
private const val LATENCY_MILLIS: Int = 50

@DavilsPlatformBinding
internal class FsEventsWatch private constructor(
    private val platform: PosixPlatform,
    private val handle: Long,
    private val root: FilePath,
    private val changes: FsEventsChanges,
    private val limits: WatchLimits,
) : WatchHandle {
    private val buffer = DirectBytes.allocated(BUFFER_SIZE)

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> {
        val timeout = timeoutMillis.coerceIn(minimumValue = 0, maximumValue = Int.MAX_VALUE.toLong()).toInt()
        val read = platform.retried {
            FsEventsNative.read(handle = handle, buffer = buffer, length = BUFFER_SIZE, timeoutMillis = timeout)
        }
        if (read < 0) return platform.failed(read)
        val events = changes.decode(FsEventsRecords.read(buffer, read.toInt()))
        val isOverflowing = events.size > limits.capacity
        return Raw.Ok(listOf(WatchEvent.Overflow(root)).takeIf { isOverflowing } ?: events)
    }

    override fun close() {
        val _ = FsEventsNative.cancel(handle)
        val _ = FsEventsNative.close(handle)
    }

    companion object {
        fun opened(platform: PosixPlatform): (String, Boolean, WatchLimits) -> Raw<WatchHandle> =
            { path, isRecursive, limits ->
                val root = FilePath.parseOrNull(path, PathStyle.Posix)
                val started = root?.let { parsed ->
                    started(platform = platform, root = parsed, isRecursive = isRecursive, limits = limits)
                }
                started ?: FileError.InvalidPath.failed()
            }

        private fun started(
            platform: PosixPlatform,
            root: FilePath,
            isRecursive: Boolean,
            limits: WatchLimits,
        ): Raw<WatchHandle> = realOf(root).then { real ->
            val text = DirectText.utf8(real)
            val changes = FsEventsChanges(root = root, realRoot = real, isRecursive = isRecursive, exists = ::exists)
            val opened = {
                FsEventsNative.open(
                    path = text.buffer,
                    length = text.length,
                    latencyMillis = LATENCY_MILLIS,
                    queueBytes = BUFFER_SIZE,
                )
            }
            platform.checked(opened) { handle ->
                FsEventsWatch(platform = platform, handle = handle, root = root, changes = changes, limits = limits)
            }
        }

        private fun realOf(root: FilePath): Raw<String> = JdkFailures.attempted {
            val given = Path.of(root.toString())
            given.toRealPath().toString()
        }

        private fun exists(path: FilePath): Boolean = Files.exists(Path.of(path.toString()), LinkOption.NOFOLLOW_LINKS)
    }
}
