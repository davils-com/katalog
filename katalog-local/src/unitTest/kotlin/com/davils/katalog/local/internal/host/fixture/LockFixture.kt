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

import com.davils.katalog.local.SymbolicLinkPolicy
import com.davils.katalog.local.internal.host.HostLock
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.host.LockTable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal class LockFixture(timeSource: TimeSource, policy: SymbolicLinkPolicy = SymbolicLinkPolicy.FollowInsideRoot) {
    val disk = MemoryDisk()
    val root: MemoryNode.Directory = disk.root(posixRoot)
    val file: MemoryNode.File = disk.file(root, LOCK)
    val table: LockTable = lockTable(timeSource)
    val host: LocalHost = hostOf(disk, HostOptions(links = policy, isOwnerOnly = true), locks = table)

    suspend fun lock(
        mode: LockMode = LockMode.Exclusive,
        timeout: Duration = 1.seconds,
        name: String = LOCK,
        creates: Boolean = false,
    ): HostResult<HostLock> = host.lock(path = listOf(name), mode = mode, timeout = timeout, creates = creates)
}
