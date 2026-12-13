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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.directories.HostPath
import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileException
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.NativeUse
import com.davils.katalog.files.ensureExists
import com.davils.katalog.files.info
import com.davils.katalog.files.list
import com.davils.katalog.files.realPath
import com.davils.katalog.local.LocalProviderConfiguration
import com.davils.katalog.local.internal.log.LocalLog
import com.davils.katalog.local.internal.provider.LocalPlatform
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class Session(
    private val rootPath: HostPath,
    private val configuration: LocalProviderConfiguration,
    private val platform: LocalPlatform,
    private val staging: Staging,
    private val log: LocalLog,
) {
    private val mutex = Mutex()
    private val closed = AtomicBoolean(false)
    private var opened: Root? = null

    val isOpen: Boolean get() = !closed.load()

    suspend fun <T> within(
        operation: FileOperation,
        block: suspend (Resolver) -> ProviderResult<T>
    ): ProviderResult<T> = try {
        val root = root(operation)
        root.directory.confined { confined ->
            verified(confined, root.key)
            val resolver = Resolver(
                root = confined,
                rootPath = root.path,
                policy = configuration.symbolicLinks,
                operation = operation,
            )
            block(resolver)
        }
    } catch (failure: FileException) {
        ProviderFailures.failed(ProviderFailures.of(failure.error, operation))
    } catch (refusal: Refused) {
        ProviderFailures.failed(refusal.failure)
    }

    fun close(): Boolean = closed.compareAndSet(expectedValue = false, newValue = true)

    private suspend fun root(operation: FileOperation): Root {
        if (closed.load()) throw Refused(ProviderFailures.closed)
        val found = mutex.withLock { opened ?: open()?.also { root -> opened = root } }
        return found ?: refused(operation)
    }

    private fun refused(operation: FileOperation): Nothing {
        log.unconfinedDisk(platform.system)
        throw Refused(FileFailure.Unsupported(operation))
    }

    private suspend fun open(): Root? {
        val disk: Disk = platform.diskOf(configuration.context, NativeUse.Prefer)
        if (!platform.isAccessConfined(disk)) return null
        val declared = disk.directory(rootPath.toFilePath())
        if (configuration.isRootCreated) declared.ensureExists { if (configuration.isOwnerOnly) ownerOnly() }
        val real = disk.directory(declared.realPath())
        attempted { staging.swept(real, real.list().map { entry -> entry.name }) }
        val paths = listOfNotNull(HostPath.parseOrNull(real.path.toString(), rootPath.style), rootPath)
        val key = real.confined { confined -> confined.info().key }
        return Root(directory = real, path = paths.first(), key = key)
    }

    private suspend fun verified(confined: DiskDirectory, key: FileKey?) {
        val isReplaced = confined.info().key != key
        if (isReplaced) throw Refused(FileFailure.ConfinementBreach)
    }

    private class Root(val directory: DiskDirectory, val path: HostPath, val key: FileKey?)
}
