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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.posix.PosixIo
import com.davils.katalog.files.internal.posix.PosixStat
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer

private const val END: Int = -1
private const val CHUNK: Int = 1_048_576
private const val SYNC_DATA: Int = 0
private const val SYNC_METADATA: Int = 1
private const val SYNC_MEDIUM: Int = 2
private const val UNLOCKED: Int = 0
private const val SHARED: Int = 1
private const val EXCLUSIVE: Int = 2

@DavilsPlatformBinding
internal class JniPosixIo(private val platform: PosixPlatform) : PosixIo {
    private val busy: Set<Int> = setOf(platform.errnos.again, platform.errnos.denied)

    override fun stat(descriptor: Int): Raw<PosixStat> {
        val record = DirectBytes.allocated(PosixStatRecord.SIZE)
        return platform.checked({ PosixIoNative.stat(descriptor.toLong(), record) }) { PosixStatRecord.decode(record) }
    }

    override fun read(descriptor: Int, position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return Raw.Ok(0)
        val size = minOf(a = length, b = CHUNK)
        val buffer = DirectBytes.allocated(size)
        val read = platform.retried {
            PosixIoNative.read(handle = descriptor.toLong(), position = position, buffer = buffer, length = size)
        }
        return when (read < 0) {
            true -> {
                platform.failed(read)
            }

            false -> {
                DirectBytes.copied(buffer = buffer, target = target, offset = offset, length = read.toInt())
                Raw.Ok(read.toInt().takeIf { read > 0 } ?: END)
            }
        }
    }

    override fun write(descriptor: Int, position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        chunked(source, offset, length) { buffer, start, size ->
            PosixIoNative.write(
                handle = descriptor.toLong(),
                position = position + start,
                buffer = buffer,
                length = size,
            )
        }

    override fun append(descriptor: Int, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        chunked(source, offset, length) { buffer, _, size -> PosixIoNative.append(descriptor.toLong(), buffer, size) }

    override fun truncate(descriptor: Int, size: Long): Raw<Unit> = stat(descriptor).then { found ->
        shrunk(descriptor, size, found.size)
    }

    override fun changeMode(descriptor: Int, mode: Int): Raw<Unit> =
        platform.unit { PosixIoNative.changeMode(descriptor.toLong(), mode) }

    override fun sync(descriptor: Int, isMetadata: Boolean): Raw<Unit> {
        val isFlushed = platform.isFullSync && synced(descriptor, SYNC_MEDIUM) == 0L
        if (isFlushed) return done
        val kind = SYNC_METADATA.takeIf { isMetadata || platform.isFullSync } ?: SYNC_DATA
        return platform.unit { synced(descriptor, kind) }
    }

    private fun synced(descriptor: Int, kind: Int): Long = platform.retried {
        PosixIoNative.sync(
            descriptor.toLong(),
            kind,
        )
    }

    override fun tryLock(descriptor: Int, position: Long, size: Long, isShared: Boolean): Raw<Boolean> {
        val kind = SHARED.takeIf { isShared } ?: EXCLUSIVE
        val outcome = locked(descriptor = descriptor, kind = kind, position = position, size = size)
        val code = platform.codeOf(outcome)
        val isBusy = outcome < 0 && code in busy
        val denied = FileError.AccessDenied.failed(code).takeIf { code == platform.errnos.badDescriptor }
        return Raw.Ok(outcome == 0L).takeIf { outcome == 0L || isBusy } ?: denied ?: platform.failed(outcome)
    }

    override fun unlock(descriptor: Int, position: Long, size: Long): Raw<Unit> {
        val outcome = locked(descriptor = descriptor, kind = UNLOCKED, position = position, size = size)
        return done.takeIf { outcome == 0L } ?: platform.failed(outcome)
    }

    override fun close(descriptor: Int) {
        val _ = PosixIoNative.close(descriptor.toLong())
    }

    private fun shrunk(descriptor: Int, size: Long, current: Long): Raw<Unit> {
        if (size >= current) return done
        return platform.unit { PosixIoNative.truncate(descriptor.toLong(), size) }
    }

    private fun locked(descriptor: Int, kind: Int, position: Long, size: Long): Long {
        val length = size.takeUnless { size == Long.MAX_VALUE } ?: 0
        val perOpenFile = platform.retried {
            PosixIoNative.lock(
                handle = descriptor.toLong(),
                isPerOpenFile = true,
                kind = kind,
                position = position,
                size = length,
            )
        }
        val isOld = perOpenFile < 0 && platform.codeOf(perOpenFile) == platform.errnos.invalid
        if (!isOld) return perOpenFile
        return platform.retried {
            PosixIoNative.lock(
                handle = descriptor.toLong(),
                isPerOpenFile = false,
                kind = kind,
                position = position,
                size = length,
            )
        }
    }

    private fun chunked(source: ByteArray, offset: Int, length: Int, call: (ByteBuffer, Int, Int) -> Long,): Raw<Int> {
        var written = 0
        var result = 0L
        var isShort = false
        while (written < length && result >= 0 && !isShort) {
            val size = minOf(a = length - written, b = CHUNK)
            val buffer = DirectBytes.of(bytes = source, offset = offset + written, length = size)
            result = platform.retried { call(buffer, written, size) }
            written += result.coerceAtLeast(0).toInt()
            isShort = result < size
        }
        val isFailed = result < 0 && written == 0
        return platform.failed(result).takeIf { isFailed } ?: Raw.Ok(written)
    }
}
