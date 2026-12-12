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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.map
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

@DavilsPlatformBinding
internal class PosixFile(private val api: PosixApi, private val descriptor: Int) : FileHandle {
    override fun read(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> =
        api.io.read(descriptor = descriptor, position = position, target = target, offset = offset, length = length)

    override fun write(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        api.io.write(descriptor = descriptor, position = position, source = source, offset = offset, length = length)

    override fun append(source: ByteArray, offset: Int, length: Int): Raw<Int> = api.io.append(
        descriptor = descriptor,
        source = source,
        offset = offset,
        length = length,
    )

    override fun size(): Raw<Long> = api.io.stat(descriptor).map { stat -> stat.size }

    override fun truncate(size: Long): Raw<Unit> = api.io.truncate(descriptor, size)

    override fun sync(isMetadata: Boolean): Raw<Unit> = api.io.sync(descriptor, isMetadata)

    override fun attributes(): Raw<FileAttributes> {
        val stat = api.io.stat(descriptor)
        return stat.map { found -> PosixAttributes.of(found, api.system) }
    }

    override fun tryLock(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?> =
        api.io.tryLock(descriptor = descriptor, position = position, size = size, isShared = isShared).map { isTaken ->
            LockHandle { api.io.unlock(descriptor, position, size) }.takeIf { isTaken }
        }

    override fun close() {
        api.io.close(descriptor)
    }
}
