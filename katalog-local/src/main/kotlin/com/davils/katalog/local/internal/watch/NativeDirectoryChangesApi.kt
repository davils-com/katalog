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

import com.davils.katalog.local.internal.binding.WatchNative
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer

@DavilsPlatformBinding
internal object NativeDirectoryChangesApi : DirectoryChangesApi {
    override fun open(path: ByteBuffer, length: Int, bufferBytes: Int): NativeResult =
        NativeResult.fromEncoded(WatchNative.openWatch(path, length, bufferBytes))

    override fun read(handle: Long, buffer: ByteBuffer, length: Int, timeoutMillis: Int): NativeResult =
        NativeResult.fromEncoded(
            WatchNative.readWatch(handle = handle, buffer = buffer, length = length, timeoutMillis = timeoutMillis),
        )

    override fun cancel(handle: Long): NativeResult = NativeResult.fromEncoded(WatchNative.cancelWatch(handle))

    override fun close(handle: Long): NativeResult = NativeResult.fromEncoded(WatchNative.closeWatch(handle))
}
