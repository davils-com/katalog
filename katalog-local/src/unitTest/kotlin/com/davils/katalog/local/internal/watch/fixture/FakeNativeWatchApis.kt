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

package com.davils.katalog.local.internal.watch.fixture

import com.davils.katalog.local.internal.watch.DirectoryChangesApi
import com.davils.katalog.local.internal.watch.FsEventsApi
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val HANDLE: Long = 11

internal class FakeNativeWatchApis : FsEventsApi, DirectoryChangesApi {
    val reads: ArrayDeque<(ByteBuffer) -> NativeResult> = ArrayDeque()
    val opened: MutableList<String> = ArrayList()
    val cancelled: MutableList<Long> = ArrayList()
    val closed: MutableList<Long> = ArrayList()
    var openResult: NativeResult = NativeResult.success(HANDLE)

    override fun open(path: ByteBuffer, length: Int, latencyMillis: Int, queueBytes: Int): NativeResult {
        val bytes = ByteArray(length)
        val view = path.duplicate()
        view.get(0, bytes)
        opened.add(bytes.decodeToString())
        return openResult
    }

    override fun open(path: ByteBuffer, length: Int, bufferBytes: Int): NativeResult {
        val view = path.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        opened.add(String(CharArray(length) { index -> view.getChar(index * Char.SIZE_BYTES) }))
        return openResult
    }

    override fun read(handle: Long, buffer: ByteBuffer, length: Int, timeoutMillis: Int): NativeResult =
        reads.removeFirstOrNull()?.invoke(buffer) ?: NativeResult.success(0)

    override fun cancel(handle: Long): NativeResult {
        cancelled.add(handle)
        return NativeResult.success(0)
    }

    override fun close(handle: Long): NativeResult {
        closed.add(handle)
        return NativeResult.success(0)
    }
}
