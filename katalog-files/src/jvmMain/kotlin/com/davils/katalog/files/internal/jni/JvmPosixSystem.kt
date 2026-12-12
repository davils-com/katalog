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
import com.davils.katalog.files.FileStore
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.jdk.JdkFailures
import com.davils.katalog.files.internal.posix.PosixSystem
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path

private const val TEMPORARY_PROPERTY: String = "java.io.tmpdir"
private const val NAME_BUFFER: Int = 1_024

@DavilsPlatformBinding
internal class JvmPosixSystem(
    private val platform: PosixPlatform,
    private val watcher: ((String, Boolean, WatchLimits) -> Raw<WatchHandle>)?,
) : PosixSystem {
    override val isNativeWatch: Boolean = watcher != null

    override fun currentDirectory(): Raw<String> = JdkFailures.attempted {
        val current = Path.of("")
        current.toAbsolutePath().toString()
    }

    override fun realPath(path: String): Raw<String> = JdkFailures.attempted {
        val given = Path.of(path)
        given.toRealPath().toString()
    }

    override fun temporaryDirectory(): String {
        val configured = Path.of(System.getProperty(TEMPORARY_PROPERTY))
        return configured.toAbsolutePath().toString()
    }

    override fun store(path: String): Raw<FileStore> = JdkFailures.attempted {
        val store = Files.getFileStore(Path.of(path))
        FileStore(
            name = store.name(),
            type = store.type(),
            isReadOnly = store.isReadOnly,
            totalSpace = store.totalSpace,
            usableSpace = store.usableSpace,
            unallocatedSpace = store.unallocatedSpace,
        )
    }

    override fun userId(name: String): Raw<Int> {
        val text = DirectText.utf8(name)
        return platform.checked({ PosixSystemNative.userId(text.buffer, text.length) }) { id -> id.toInt() }
    }

    override fun groupId(name: String): Raw<Int> {
        val text = DirectText.utf8(name)
        return platform.checked({ PosixSystemNative.groupId(text.buffer, text.length) }) { id -> id.toInt() }
    }

    override fun userName(id: Int): String? = named { buffer -> PosixSystemNative.userName(id, buffer, NAME_BUFFER) }

    override fun groupName(id: Int): String? = named { buffer -> PosixSystemNative.groupName(id, buffer, NAME_BUFFER) }

    override fun watch(path: String, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> =
        watcher?.invoke(path, isRecursive, limits) ?: FileError.Unsupported.failed()

    override fun pause(millis: Long) {
        Thread.sleep(millis)
    }

    private fun named(call: (ByteBuffer) -> Long): String? {
        val buffer = DirectBytes.allocated(NAME_BUFFER)
        val length = platform.retried { call(buffer) }
        if (length <= 0) return null
        return DirectBytes.bytesOf(buffer, length.toInt()).decodeToString()
    }
}
