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

package com.davils.katalog.local.internal.host.fixture

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.LockTable
import com.davils.kore.core.identity.UuidV7
import com.davils.kore.core.identity.generator.UuidGenerator
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

internal const val CONTENT: String = "content"
internal const val FILE: String = "file"
internal const val INNER: String = "inner"
internal const val LOCK: String = "lock"
internal const val ROOT_TEXT: String = "/srv/katalog"
internal const val WINDOWS_ROOT_TEXT: String = """C:\srv\katalog"""

internal val posixRoot: HostPath = HostPath.parse(ROOT_TEXT, PathStyle.Posix)
internal val windowsRoot: HostPath = HostPath.parse(WINDOWS_ROOT_TEXT, PathStyle.Windows)

internal val fixedUuids: UuidGenerator<UuidV7> = UuidGenerator { UuidV7.parse("01936a2e-7c3f-7b2a-8d4e-1f2a3b4c5d6e") }

internal fun fixedStaging(): String {
    val uuid = fixedUuids.next().toString()
    return ReservedNames.staging(uuid.filter { character -> character != '-' })
}

internal fun lockTable(timeSource: TimeSource = TimeSource.Monotonic): LockTable =
    LockTable(pollInterval = 10.milliseconds, timeSource = timeSource)

internal fun hostOf(
    disk: MemoryDisk,
    options: HostOptions = HostOptions(),
    root: HostPath = posixRoot,
    locks: LockTable = lockTable(),
): LocalHost {
    disk.root(root)
    val opened = LocalHost.open(disk = disk, rootPath = root, options = options, locks = locks)
    return (opened as HostResult.Ok).value
}

internal fun <T> HostResult<T>.value(): T = (this as HostResult.Ok).value

internal fun HostResult<*>.failure(): Any? = (this as? HostResult.Failed)?.failure
