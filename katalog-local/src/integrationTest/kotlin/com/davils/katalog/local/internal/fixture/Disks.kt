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

package com.davils.katalog.local.internal.fixture

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.directories.toHostPath
import com.davils.katalog.local.internal.binding.NativeApis
import com.davils.katalog.local.internal.host.HostLock
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.host.LockTable
import com.davils.katalog.local.internal.host.map
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.attribute.PosixFilePermissions
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

private const val READ_LENGTH: Int = 64

internal object Disks {
    private val system: String = System.getProperty("os.name").orEmpty()

    val isPosix: Boolean = PathStyle.current == PathStyle.Posix
    val isLinux: Boolean = system.startsWith("Linux")
    val isMac: Boolean = system.startsWith("Mac")
    val isWindows: Boolean = PathStyle.current == PathStyle.Windows
    val isSecure: Boolean = isPosix && hasSecureStreams()

    fun temporary(prefix: String): Path {
        val created = Files.createTempDirectory(prefix)
        return created.toRealPath()
    }

    fun host(root: Path, options: HostOptions = HostOptions()): LocalHost {
        val candidates = NativeApis.disks().candidates(PathStyle.current)
        val disk = candidates.first()
        val locks = LockTable(pollInterval = 5.milliseconds, timeSource = TimeSource.Monotonic)
        val opened = LocalHost.open(disk = disk, rootPath = root.toHostPath(), options = options, locks = locks)
        return opened.value()
    }

    fun text(host: LocalHost, vararg names: String): HostResult<String> {
        val read = host.read(names.toList(), offset = 0, length = READ_LENGTH)
        return read.map { bytes -> bytes.decodeToString() }
    }

    fun names(host: LocalHost, vararg names: String): List<String> {
        val listing = host.list(names.toList()).value()
        return listing.entries.map { entry -> entry.name }
    }

    fun permissions(path: Path): String = PosixFilePermissions.toString(Files.getPosixFilePermissions(path))

    fun count(directory: Path): Long = Files.list(directory).use { entries -> entries.count() }

    fun <T> HostResult<T>.value(): T = (this as HostResult.Ok).value

    fun HostResult<*>.failure(): Any? = (this as? HostResult.Failed)?.failure

    private fun hasSecureStreams(): Boolean {
        val directory = Files.createTempDirectory("katalog-secure")
        return Files.newDirectoryStream(directory).use { stream -> stream is SecureDirectoryStream<*> }
    }
}

internal suspend fun LocalHost.locked(name: String, mode: LockMode, timeout: Duration): HostResult<HostLock> =
    lock(path = listOf(name), mode = mode, timeout = timeout, creates = true)
