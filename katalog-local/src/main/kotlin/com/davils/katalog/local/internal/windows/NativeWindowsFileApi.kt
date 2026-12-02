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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.binding.LocalNative
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer

@DavilsPlatformBinding
internal object NativeWindowsFileApi : WindowsFileApi {
    override fun openRoot(path: ByteBuffer, length: Int): NativeResult = encoded(LocalNative.openRoot(path, length))

    override fun openBeneath(
        parent: Long,
        name: ByteBuffer,
        nameLength: Int,
        request: OpenRequest,
        descriptor: ByteBuffer,
        descriptorLength: Int,
    ): NativeResult = encoded(
        LocalNative.openBeneath(
            parent = parent,
            name = name,
            nameLength = nameLength,
            access = request.access,
            options = request.options,
            flags = request.flags,
            descriptor = descriptor,
            descriptorLength = descriptorLength,
        ),
    )

    override fun close(handle: Long): NativeResult = encoded(LocalNative.closeFile(handle))

    override fun read(handle: Long, position: Long, buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.readFile(handle = handle, position = position, buffer = buffer, length = length))

    override fun write(handle: Long, position: Long, buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.writeFile(handle = handle, position = position, buffer = buffer, length = length))

    override fun flush(handle: Long): NativeResult = encoded(LocalNative.flushFile(handle))

    override fun stat(handle: Long, buffer: ByteBuffer): NativeResult = encoded(LocalNative.statFile(handle, buffer))

    override fun identify(handle: Long, buffer: ByteBuffer): NativeResult =
        encoded(LocalNative.identifyFile(handle, buffer))

    override fun readDirectory(handle: Long, buffer: ByteBuffer, length: Int, restart: Boolean): NativeResult =
        encoded(LocalNative.readDirectory(handle = handle, buffer = buffer, length = length, restart = restart))

    override fun rename(
        handle: Long,
        targetParent: Long,
        name: ByteBuffer,
        nameLength: Int,
        replaces: Boolean,
    ): NativeResult = encoded(
        LocalNative.renameFile(
            handle = handle,
            targetParent = targetParent,
            name = name,
            nameLength = nameLength,
            replaces = replaces,
        ),
    )

    override fun dispose(handle: Long): NativeResult = encoded(LocalNative.disposeFile(handle))

    override fun finalPath(handle: Long, buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.finalPath(handle, buffer, length))

    override fun readReparse(handle: Long, buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.readReparse(handle, buffer, length))

    override fun writeReparse(handle: Long, buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.writeReparse(handle, buffer, length))

    override fun lock(handle: Long, isExclusive: Boolean): NativeResult = encoded(
        LocalNative.lockFile(handle, isExclusive),
    )

    override fun unlock(handle: Long): NativeResult = encoded(LocalNative.unlockFile(handle))

    override fun setAttributes(handle: Long, attributes: Int): NativeResult =
        encoded(LocalNative.setFileAttributes(handle, attributes))

    override fun currentUserSid(buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.currentUserSid(buffer, length))

    override fun ownerSid(handle: Long, buffer: ByteBuffer, length: Int): NativeResult =
        encoded(LocalNative.ownerSid(handle, buffer, length))

    private fun encoded(value: Long): NativeResult = NativeResult.fromEncoded(value)
}
