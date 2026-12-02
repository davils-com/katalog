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

package com.davils.katalog.local.internal.binding

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer

@DavilsPlatformBinding
internal object WatchNative {
    @JvmStatic
    external fun openWatch(path: ByteBuffer, length: Int, bufferBytes: Int): Long

    @JvmStatic
    external fun readWatch(handle: Long, buffer: ByteBuffer, length: Int, timeoutMillis: Int): Long

    @JvmStatic
    external fun cancelWatch(handle: Long): Long

    @JvmStatic
    external fun closeWatch(handle: Long): Long

    @JvmStatic
    external fun openStream(path: ByteBuffer, length: Int, latencyMillis: Int, queueBytes: Int): Long

    @JvmStatic
    external fun readStream(handle: Long, buffer: ByteBuffer, length: Int, timeoutMillis: Int): Long

    @JvmStatic
    external fun cancelStream(handle: Long): Long

    @JvmStatic
    external fun closeStream(handle: Long): Long
}
