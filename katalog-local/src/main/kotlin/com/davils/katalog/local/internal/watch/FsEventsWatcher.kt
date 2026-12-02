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

import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.binding.NativeHandle
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer
import kotlin.time.Duration

private const val ECANCELED: Long = 89
private const val EBADF: Long = 9

internal class FsEventsWatcher private constructor(
    private val api: FsEventsApi,
    private val handle: NativeHandle,
    private val decoder: FsEventsDecoder,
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
        if (!result.isSuccess) return failureOf(result).failed()
        return HostResult.Ok(decoder.decode(buffer, result.value.toInt()))
    }

    override fun close() {
        if (handle.isOpen) api.cancel(handle.value)
        handle.close()
    }

    companion object {
        fun start(
            api: FsEventsApi,
            root: String,
            decoder: FsEventsDecoder,
            latencyMillis: Int,
        ): HostResult<FsEventsWatcher> {
            val bytes = root.encodeToByteArray()
            val path = ByteBuffer.allocateDirect(maxOf(a = bytes.size, b = 1)).put(bytes)
            val result = api.open(
                path = path,
                length = bytes.size,
                latencyMillis = latencyMillis,
                queueBytes = LocalLimits.WATCH_BUFFER_BYTES,
            )
            if (!result.isSuccess) return HostFailure.Unsupported.failed()
            return HostResult.Ok(
                FsEventsWatcher(api, NativeHandle(result.value) { value -> api.close(value) }, decoder),
            )
        }

        private fun failureOf(result: NativeResult): HostFailure =
            HostFailure.Closed.takeIf { result.errorCode == ECANCELED || result.errorCode == EBADF } ?: HostFailure.Io
    }
}
