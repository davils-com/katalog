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

package com.davils.katalog.local.internal.posix

import com.davils.katalog.local.internal.host.FileNode
import com.davils.katalog.local.internal.host.HeldLock
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

@DavilsPlatformBinding
internal class JdkFile(private val channel: FileChannel) : FileNode {
    override fun read(position: Long, target: ByteBuffer): HostResult<Int> =
        JdkFailures.attempted { channel.read(target, position) }

    override fun write(position: Long, source: ByteBuffer): HostResult<Int> =
        JdkFailures.attempted { channel.write(source, position) }

    override fun append(source: ByteBuffer): HostResult<Int> = JdkFailures.attempted { channel.write(source) }

    override fun size(): HostResult<Long> = JdkFailures.attempted { channel.size() }

    override fun force(): HostResult<Unit> = JdkFailures.attempted { channel.force(true) }

    override fun identity(): NodeIdentity? = null

    override fun tryLock(isShared: Boolean): HostResult<HeldLock?> = JdkFailures.attempted {
        val lock = channel.tryLock(0, Long.MAX_VALUE, isShared)
        lock?.let { held -> HeldLock { JdkFailures.attempted { held.release() } } }
    }

    override fun close() {
        JdkFailures.attempted { channel.close() }
    }
}
