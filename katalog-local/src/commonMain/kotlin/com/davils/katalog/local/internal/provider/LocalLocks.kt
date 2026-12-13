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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.provider.ProviderLock
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.files.FileChannel
import com.davils.katalog.files.FileLock
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.disk.OpenResources
import com.davils.katalog.local.internal.disk.Refused
import com.davils.katalog.local.internal.disk.Resolver
import com.davils.katalog.local.internal.log.LocalLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal class LocalLocks(private val log: LocalLog, limit: Int = LocalLimits.MAX_LOCKS) {
    private val held = OpenResources(limit)

    suspend fun locked(
        resolver: Resolver,
        names: List<String>,
        isShared: Boolean,
        timeout: Duration,
    ): ProviderResult<ProviderLock> {
        val location = resolver.leafOf(names)
        LocalAttributes.checked(location, FileKind.File)
        val channel = location.file().open {
            read()
            if (!isShared) write()
        }
        val taken = taken(channel = channel, isShared = isShared, timeout = timeout)
        return ProviderResult.Success(registered(channel, taken))
    }

    fun closeAll() {
        held.closeAll()
    }

    private fun registered(channel: FileChannel, taken: FileLock): LocalLock {
        val made = LocalLock(
            isShared = taken.isShared,
            log = log,
            released = { taken.release() },
            closed = { self ->
                channel.close()
                held.remove(self)
            },
        )
        return held.registered(made)
    }

    private suspend fun taken(channel: FileChannel, isShared: Boolean, timeout: Duration): FileLock {
        var taken: FileLock? = null
        try {
            taken = awaited(channel = channel, isShared = isShared, timeout = timeout)
        } finally {
            if (taken == null) channel.close()
        }
        return taken ?: throw Refused(FileFailure.Locked)
    }

    private suspend fun awaited(channel: FileChannel, isShared: Boolean, timeout: Duration): FileLock? =
        channel.tryLock(shared = isShared) ?: withTimeoutOrNull(timeout) { polled(channel, isShared) }

    private tailrec suspend fun polled(channel: FileChannel, isShared: Boolean): FileLock {
        delay(POLL)
        return channel.tryLock(shared = isShared) ?: polled(channel, isShared)
    }

    private companion object {
        val POLL: Duration = 10.milliseconds
    }
}
