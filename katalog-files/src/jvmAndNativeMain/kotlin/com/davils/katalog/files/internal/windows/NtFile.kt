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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.OnceRelease
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then

private const val END: Int = -1
private const val AT_END: Long = -1

internal class NtFile(private val api: NtApi, private val handle: Long, private val isWritable: Boolean) : FileHandle {
    private val release = OnceRelease()
    private val busy: Set<Int> = setOf(NtErrors.ERROR_LOCK_VIOLATION, NtErrors.ERROR_IO_PENDING)

    override fun read(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return live().map { 0 }
        val read = live().then {
            val result = api.read(
                handle = handle,
                position = position,
                target = target,
                offset = offset,
                length = length,
            )
            NtErrors.decoded(result)
        }
        val counted = read.then { count -> counted(count, length) }
        return counted.map { count -> END.takeIf { count == 0 } ?: count }
    }

    override fun write(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        written(position = position, source = source, offset = offset, length = length)

    override fun append(source: ByteArray, offset: Int, length: Int): Raw<Int> =
        written(position = AT_END, source = source, offset = offset, length = length)

    override fun size(): Raw<Long> {
        val stat = live().then { NtQueries.stat(api, handle) }
        return stat.map { found -> found.size }
    }

    override fun truncate(size: Long): Raw<Unit> {
        val stat = live().then { NtQueries.stat(api, handle) }
        return stat.then { found ->
            done.takeIf { size >= found.size } ?: NtErrors.unit(
                api.truncate(handle = handle, size = size),
            )
        }
    }

    override fun sync(isMetadata: Boolean): Raw<Unit> = live().then { NtErrors.unit(api.flush(handle)) }

    override fun attributes(): Raw<FileAttributes> = live().then { NtQueries.attributes(api, handle) }

    override fun tryLock(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?> {
        val isRefused = !isShared && !isWritable
        val allowed = live().then { FileError.AccessDenied.failed().takeIf { isRefused } ?: done }
        return allowed.then { locked(position = position, size = size, isShared = isShared) }
    }

    override fun close() {
        if (release.claim()) api.close(handle)
    }

    private fun locked(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?> {
        val result = api.lock(handle = handle, position = position, size = size, isExclusive = !isShared)
        val isBusy = NtErrors.codeOf(result) in busy
        if (isBusy) return Raw.Ok(null)
        return NtErrors.decoded(result).map { LockHandle { unlocked(position, size) } }
    }

    private fun unlocked(position: Long, size: Long): Raw<Unit> =
        live().then { NtErrors.unit(api.unlock(handle = handle, position = position, size = size)) }

    private fun written(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (length == 0) return live().map { 0 }
        val written = live().then {
            val result = api.write(
                handle = handle,
                position = position,
                source = source,
                offset = offset,
                length = length,
            )
            NtErrors.decoded(result)
        }
        return written.then { count -> counted(count, length) }
    }

    private fun counted(count: Long, length: Int): Raw<Int> =
        Raw.Ok(count.toInt()).takeIf { count <= length } ?: FileError.Failed.failed()

    private fun live(): Raw<Unit> = FileError.Closed.failed().takeIf { release.isReleased } ?: done
}
