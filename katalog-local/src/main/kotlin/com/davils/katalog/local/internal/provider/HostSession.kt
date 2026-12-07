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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.directories.HostPath
import com.davils.katalog.local.LocalProviderConfiguration
import com.davils.katalog.local.internal.host.DiskApi
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.LocalHost
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.failureOrNull
import com.davils.katalog.local.internal.host.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard

internal class HostSession(
    private val root: HostPath,
    configuration: LocalProviderConfiguration,
    private val platform: LocalPlatform,
) {
    private val guard = guard()
    private val options = HostOptions(
        links = configuration.symbolicLinks,
        durability = configuration.durability,
        isOwnerOnly = configuration.isOwnerOnly,
        isCreatingRoot = configuration.isRootCreated,
        stagingGrace = configuration.stagingGrace,
        nowMillis = { configuration.clock.now().toEpochMilliseconds() },
    )
    private var host: LocalHost? = null
    private var isClosed = false

    val isOpen: Boolean get() = guard.locked { !isClosed }

    fun opened(): HostResult<LocalHost> = guard.locked { current() }

    fun close(): Boolean {
        var isFirstClose = false
        val closing = guard.locked {
            isFirstClose = !isClosed
            isClosed = true
            val open = host
            host = null
            open
        }
        closing?.close()
        return isFirstClose
    }

    private fun current(): HostResult<LocalHost> {
        if (isClosed) return HostFailure.Closed.failed()
        return host?.let { open -> HostResult.Ok(open) } ?: openedFrom(platform.disks.candidates(root.style))
    }

    private tailrec fun openedFrom(remaining: List<DiskApi>): HostResult<LocalHost> {
        val disk = remaining.firstOrNull()
        val outcome = disk?.let { candidate ->
            LocalHost.open(
                disk = candidate,
                rootPath = root,
                options = options,
                locks = platform.locks,
            )
        }
            ?: HostFailure.Unsupported.failed()
        val isFallingBack = outcome.failureOrNull() == HostFailure.Unsupported && remaining.size > 1
        if (!isFallingBack) return outcome.also { opened -> host = opened.valueOrNull() }
        return openedFrom(remaining.drop(1))
    }
}
