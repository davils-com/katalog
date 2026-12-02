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
internal object LocalNative {
    @JvmStatic
    external fun openRoot(path: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun openBeneath(
        parent: Long,
        name: ByteBuffer,
        nameLength: Int,
        access: Int,
        options: Int,
        flags: Int,
        descriptor: ByteBuffer,
        descriptorLength: Int,
    ): Long

    @JvmStatic
    external fun closeFile(handle: Long): Long

    @JvmStatic
    external fun readFile(handle: Long, position: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun writeFile(handle: Long, position: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun flushFile(handle: Long): Long

    @JvmStatic
    external fun statFile(handle: Long, buffer: ByteBuffer): Long

    @JvmStatic
    external fun identifyFile(handle: Long, buffer: ByteBuffer): Long

    @JvmStatic
    external fun readDirectory(handle: Long, buffer: ByteBuffer, length: Int, restart: Boolean): Long

    @JvmStatic
    external fun renameFile(
        handle: Long,
        targetParent: Long,
        name: ByteBuffer,
        nameLength: Int,
        replaces: Boolean,
    ): Long

    @JvmStatic
    external fun disposeFile(handle: Long): Long

    @JvmStatic
    external fun finalPath(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun readReparse(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun writeReparse(handle: Long, buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun lockFile(handle: Long, exclusive: Boolean): Long

    @JvmStatic
    external fun unlockFile(handle: Long): Long

    @JvmStatic
    external fun setFileAttributes(handle: Long, attributes: Int): Long

    @JvmStatic
    external fun currentUserSid(buffer: ByteBuffer, length: Int): Long

    @JvmStatic
    external fun ownerSid(handle: Long, buffer: ByteBuffer, length: Int): Long
}
