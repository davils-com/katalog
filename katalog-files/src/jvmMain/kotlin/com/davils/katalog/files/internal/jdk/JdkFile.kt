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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.Raw
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

@DavilsPlatformBinding
internal class JdkFile(private val channel: FileChannel, private val reader: () -> Raw<FileAttributes>) : FileHandle {
    override fun read(position: Long, target: ByteArray, offset: Int, length: Int): Raw<Int> =
        JdkFailures.attempted { channel.read(ByteBuffer.wrap(target, offset, length), position) }

    override fun write(position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> =
        JdkFailures.attempted { channel.write(ByteBuffer.wrap(source, offset, length), position) }

    override fun append(source: ByteArray, offset: Int, length: Int): Raw<Int> =
        JdkFailures.attempted { channel.write(ByteBuffer.wrap(source, offset, length)) }

    override fun size(): Raw<Long> = JdkFailures.attempted { channel.size() }

    override fun truncate(size: Long): Raw<Unit> = JdkFailures.attempted { channel.truncate(size) }.let { truncated ->
        truncated as? Raw.Failed ?: Raw.Ok(Unit)
    }

    override fun sync(isMetadata: Boolean): Raw<Unit> = JdkFailures.attempted { channel.force(isMetadata) }

    override fun attributes(): Raw<FileAttributes> = reader()

    override fun tryLock(position: Long, size: Long, isShared: Boolean): Raw<LockHandle?> = JdkFailures.attempted {
        val lock = channel.tryLock(position, size, isShared)
        lock?.let { held -> LockHandle { JdkFailures.attempted { held.release() } } }
    }

    override fun close() {
        JdkFailures.attempted { channel.close() }
    }
}
