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

package com.davils.katalog.local.internal.watch

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.binding.NativeHandle
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NameRules
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.windows.WideText
import com.davils.katalog.local.internal.windows.WindowsConstants
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer
import kotlin.time.Duration

private const val ERROR_INVALID_HANDLE: Long = 6

internal class DirectoryChangesWatcher private constructor(
    private val api: DirectoryChangesApi,
    private val handle: NativeHandle,
) : Watcher {
    private val buffer = ByteBuffer.allocateDirect(LocalLimits.WATCH_BUFFER_BYTES)

    override val coverage: WatchCoverage = WatchCoverage.Full

    override fun poll(timeout: Duration): HostResult<List<WatchHint>> {
        val result = api.read(
            handle = handle.value,
            buffer = buffer,
            length = LocalLimits.WATCH_BUFFER_BYTES,
            timeoutMillis = NativeTimeouts.millisOf(timeout),
        )
        if (!result.isSuccess) return outcomeOf(result)
        return HostResult.Ok(decode(buffer, result.value.toInt()))
    }

    override fun close() {
        if (handle.isOpen) api.cancel(handle.value)
        handle.close()
    }

    companion object {
        private val kinds: Map<Int, WatchKind> = mapOf(
            1 to WatchKind.Created,
            2 to WatchKind.Removed,
            3 to WatchKind.Modified,
            4 to WatchKind.RenamedFrom,
            5 to WatchKind.RenamedTo,
        )

        private val overflow: List<WatchHint> = listOf(WatchHint(WatchKind.Overflow, emptyList()))

        fun start(api: DirectoryChangesApi, root: String): HostResult<DirectoryChangesWatcher> {
            val path = WideText.of(root)
            val result = api.open(
                path = path.buffer,
                length = path.length,
                bufferBytes = LocalLimits.WATCH_BUFFER_BYTES,
            )
            if (!result.isSuccess) return HostFailure.Unsupported.failed()
            return HostResult.Ok(DirectoryChangesWatcher(api, NativeHandle(result.value) { value -> api.close(value) }))
        }

        fun decode(buffer: ByteBuffer, length: Int): List<WatchHint> {
            if (length == 0) return emptyList()
            return hintsOf(DirectoryChangeRecords.read(buffer, length))
        }

        private fun hintsOf(records: List<Pair<Int, String>>?): List<WatchHint> {
            if (records == null) return overflow
            return records.mapNotNull { (action, name) -> hintOf(action, name) }
        }

        private fun hintOf(action: Int, name: String): WatchHint? {
            val names = name.split('\\').filter { part -> part.isNotEmpty() }
            val isUsable = names.isNotEmpty() && names.all { part -> NameRules.isValid(part, PathStyle.Windows) }
            if (!isUsable) return null
            return WatchHint(kinds[action] ?: WatchKind.Overflow, names)
        }

        private fun outcomeOf(result: NativeResult): HostResult<List<WatchHint>> {
            val code = result.errorCode
            if (code == WindowsConstants.ERROR_NOTIFY_ENUM_DIR) return HostResult.Ok(overflow)
            val isClosed = code == WindowsConstants.ERROR_OPERATION_ABORTED || code == ERROR_INVALID_HANDLE
            return (HostFailure.Closed.takeIf { isClosed } ?: HostFailure.Io).failed()
        }
    }
}
