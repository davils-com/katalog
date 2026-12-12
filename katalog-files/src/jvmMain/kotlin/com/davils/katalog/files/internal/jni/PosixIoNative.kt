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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer

@DavilsPlatformBinding
internal object PosixIoNative {
    @JvmStatic
    external fun stat(handle: Long, record: ByteBuffer): Long

    @JvmStatic
    external fun read(handle: Long, position: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun write(handle: Long, position: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun append(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun truncate(handle: Long, size: Long): Long

    @JvmStatic
    external fun changeMode(handle: Long, mode: Int): Long

    @JvmStatic
    external fun sync(handle: Long, kind: Int): Long

    @JvmStatic
    external fun lock(handle: Long, isPerOpenFile: Boolean, kind: Int, position: Long, size: Long): Long

    @JvmStatic
    external fun close(handle: Long): Long
}
