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

import com.davils.katalog.files.internal.windows.NtApi
import com.davils.katalog.files.internal.windows.NtRequest
import com.davils.katalog.files.internal.windows.NtTimes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer

private const val DISPOSITION_BITS: Int = 8
private const val CHUNK: Int = 1_048_576

@DavilsPlatformBinding
internal object JniNtApi : NtApi {
    override fun openRoot(path: String, isSearching: Boolean): Long {
        val text = DirectText.utf16(WindowsNames.extended(path))
        return NtHandleNative.openRoot(text.buffer, text.length, isSearching)
    }

    override fun openBeneath(parent: Long, name: String, request: NtRequest, descriptor: String): Long {
        val text = DirectText.utf16(name)
        val security = DirectText.utf16(descriptor)
        return NtHandleNative.openBeneath(
            parent = parent,
            name = text.buffer,
            characters = text.length,
            access = request.access,
            options = request.options,
            flags = request.disposition or (request.objectAttributes shl DISPOSITION_BITS),
            descriptor = security.buffer,
            descriptorCharacters = security.length,
        )
    }

    override fun close(handle: Long): Long = NtHandleNative.close(handle)

    override fun finalPath(handle: Long, target: ByteArray): Long =
        text(target) { buffer, characters -> NtHandleNative.finalPath(handle, buffer, characters) }

    override fun currentUserSid(target: ByteArray): Long =
        text(target) { buffer, characters -> NtHandleNative.currentUserSid(buffer, characters) }

    override fun read(handle: Long, position: Long, target: ByteArray, offset: Int, length: Int): Long {
        val size = minOf(a = length, b = CHUNK).coerceAtLeast(0)
        val buffer = DirectBytes.allocated(size)
        val read = NtIoNative.read(handle = handle, position = position, buffer = buffer, length = size)
        if (read > 0) DirectBytes.copied(buffer = buffer, target = target, offset = offset, length = read.toInt())
        return read
    }

    override fun write(handle: Long, position: Long, source: ByteArray, offset: Int, length: Int): Long {
        val size = minOf(a = length, b = CHUNK).coerceAtLeast(0)
        val buffer = DirectBytes.of(bytes = source, offset = offset, length = size)
        return NtIoNative.write(handle = handle, position = position, buffer = buffer, length = size)
    }

    override fun flush(handle: Long): Long = NtIoNative.flush(handle)

    override fun truncate(handle: Long, size: Long): Long = NtIoNative.truncate(handle, size)

    override fun lock(handle: Long, position: Long, size: Long, isExclusive: Boolean): Long =
        NtIoNative.lock(handle = handle, position = position, size = size, isExclusive = isExclusive)

    override fun unlock(handle: Long, position: Long, size: Long): Long = NtIoNative.unlock(handle, position, size)

    override fun stat(handle: Long, target: ByteArray): Long =
        record(target) { buffer -> NtInformationNative.stat(handle, buffer, target.size) }

    override fun identify(handle: Long, target: ByteArray): Long =
        record(target) { buffer -> NtInformationNative.identify(handle, buffer, target.size) }

    override fun readDirectory(handle: Long, target: ByteArray, isRestarting: Boolean): Long = bytes(target) { buffer ->
        NtInformationNative.readDirectory(
            handle = handle,
            buffer = buffer,
            length = target.size,
            isRestarting = isRestarting,
        )
    }

    override fun rename(handle: Long, targetParent: Long, name: String, isReplacing: Boolean): Long {
        val text = DirectText.utf16(name)
        return NtInformationNative.rename(
            handle = handle,
            targetParent = targetParent,
            name = text.buffer,
            characters = text.length,
            isReplacing = isReplacing,
        )
    }

    override fun link(handle: Long, targetParent: Long, name: String): Long {
        val text = DirectText.utf16(name)
        return NtInformationNative.link(
            handle = handle,
            targetParent = targetParent,
            name = text.buffer,
            characters = text.length,
        )
    }

    override fun dispose(handle: Long): Long = NtInformationNative.dispose(handle)

    override fun readReparse(handle: Long, target: ByteArray): Long =
        bytes(target) { buffer -> NtInformationNative.readReparse(handle, buffer, target.size) }

    override fun writeReparse(handle: Long, source: ByteArray, length: Int): Long {
        val size = length.coerceIn(minimumValue = 0, maximumValue = source.size)
        return NtInformationNative.writeReparse(
            handle = handle,
            buffer = DirectBytes.of(bytes = source, offset = 0, length = size),
            length = length,
        )
    }

    override fun setBasic(handle: Long, times: NtTimes, attributes: Int): Long = NtInformationNative.setBasic(
        handle = handle,
        creation = times.creation,
        lastAccess = times.lastAccess,
        lastWrite = times.lastWrite,
        attributes = attributes,
    )

    override fun ownerSid(handle: Long, target: ByteArray): Long =
        text(target) { buffer, characters -> NtInformationNative.ownerSid(handle, buffer, characters) }

    private fun record(target: ByteArray, call: (ByteBuffer) -> Long): Long {
        val buffer = DirectBytes.allocated(target.size)
        val result = call(buffer)
        if (result >= 0) DirectBytes.copied(buffer = buffer, target = target, offset = 0, length = target.size)
        return result
    }

    private fun bytes(target: ByteArray, call: (ByteBuffer) -> Long): Long {
        val buffer = DirectBytes.allocated(target.size)
        val result = call(buffer)
        val size = minOf(a = result, b = target.size.toLong()).toInt()
        if (result > 0) DirectBytes.copied(buffer = buffer, target = target, offset = 0, length = size)
        return result
    }

    private fun text(target: ByteArray, call: (ByteBuffer, Int) -> Long): Long {
        val buffer = DirectBytes.allocated(target.size)
        val result = call(buffer, target.size / Char.SIZE_BYTES)
        val size = minOf(a = result * Char.SIZE_BYTES, b = target.size.toLong()).toInt()
        if (result > 0) DirectBytes.copied(buffer = buffer, target = target, offset = 0, length = size)
        return result
    }
}
