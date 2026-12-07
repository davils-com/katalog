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

@file:OptIn(DavilsInternal::class, DavilsExperimental::class)

package com.davils.katalog.core.internal.layer

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.internal.log.MountLog
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.provider.FileProvider
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.core.provider.getOrNull
import com.davils.kore.core.annotation.DavilsExperimental
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.SingleFlight
import com.davils.kore.core.concurrency.guard
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val CLOSED: String = "the archive was closed"

internal class LayerCache(private val maxOpen: Int, private val log: MountLog) {
    private val lock: Guard = guard()
    private val layers: LinkedHashMap<Path, Layer> = LinkedHashMap()
    private val flights: SingleFlight<Path, ProviderResult<Layer>> = SingleFlight()
    private var isClosed: Boolean = false

    suspend fun acquire(
        path: Path,
        attributes: FileAttributes,
        parent: Lease?,
        open: suspend () -> ProviderResult<FileProvider>,
    ): ProviderResult<Lease> {
        val stale = mutableListOf<Layer>()
        val cached = lock.locked { cachedLease(path, attributes, stale) }
        val failure = closedAll(stale)
        if (cached != null) parent?.release()
        failure?.let { cause -> log.archiveCloseFailed(cause) }
        return cached?.let { lease ->
            ProviderResult.Success(
                lease,
            )
        } ?: opened(path = path, attributes = attributes, parent = parent, open = open)
    }

    suspend fun close(): Throwable? {
        val open = lock.locked {
            isClosed = true
            val all = layers.values.toList()
            layers.clear()
            all.onEach { layer -> layer.isEvicted = true }.filter { layer -> layer.leases == 0 }
        }
        return closedAll(open)
    }

    internal suspend fun released(layer: Layer) {
        val isDue = lock.locked {
            layer.leases--
            layer.isEvicted && layer.leases == 0
        }
        val failure = layer.takeIf { isDue }?.let { due -> closed(due) }
        failure?.let { cause -> log.archiveCloseFailed(cause) }
    }

    private suspend fun opened(
        path: Path,
        attributes: FileAttributes,
        parent: Lease?,
        open: suspend () -> ProviderResult<FileProvider>,
    ): ProviderResult<Lease> {
        var isLeader = false
        val flight = flights.run(path) {
            isLeader = true
            inserted(path = path, attributes = attributes, parent = parent, open = open)
        }
        if (!isLeader) parent?.release()
        val layer = flight.getOrNull() ?: return flight as ProviderResult.Failure
        val lease = lock.locked {
            val created = Lease(layer, this).takeUnless { layer.isClosed }
            created?.also { layer.leases++ }
        }
        return lease?.let { found ->
            ProviderResult.Success(
                found,
            )
        } ?: ProviderResult.Failure(FileFailure.Unavailable(CLOSED))
    }

    private suspend fun inserted(
        path: Path,
        attributes: FileAttributes,
        parent: Lease?,
        open: suspend () -> ProviderResult<FileProvider>,
    ): ProviderResult<Layer> {
        val opened = attempted { open() }.getOrElse { cause -> ProviderResult.Failure(FileFailure.Failed(cause)) }
        val provider = opened.getOrNull()
        if (provider == null) {
            parent?.release()
            return opened as ProviderResult.Failure
        }
        val layer = Layer(provider, attributes, parent)
        val evicted = lock.locked { admitted(path, layer) }
        val failure = closedAll(evicted)
        failure?.let { cause -> log.archiveCloseFailed(cause) }
        return ProviderResult.Success(layer)
    }

    private fun cachedLease(path: Path, attributes: FileAttributes, stale: MutableList<Layer>): Lease? {
        val layer = layers.remove(path) ?: return null
        val isFresh = layer.matches(attributes)
        if (!isFresh) stale += evict(layer)
        if (isFresh) layers[path] = layer
        if (isFresh) layer.leases++
        return Lease(layer, this).takeIf { isFresh }
    }

    private fun admitted(path: Path, layer: Layer): List<Layer> {
        val evicted = mutableListOf<Layer>()
        if (isClosed) {
            layer.isEvicted = true
            return listOf(layer)
        }
        layers.remove(path)?.let { replaced -> evicted += evict(replaced) }
        layers[path] = layer
        while (layers.size > maxOpen) {
            val others = layers.keys.filter { key -> key != path }
            val oldest = others.firstOrNull { key -> layers.getValue(key).leases == 0 } ?: others.first()
            evicted += evict(layers.getValue(oldest))
            layers.remove(oldest)
        }
        return evicted
    }

    private fun evict(layer: Layer): List<Layer> {
        layer.isEvicted = true
        return listOf(layer).filter { candidate -> candidate.leases == 0 }
    }

    private suspend fun closedAll(closing: List<Layer>): Throwable? {
        var first: Throwable? = null
        closing.forEach { layer ->
            val failure = closed(layer)
            first = first ?: failure
        }
        return first
    }

    private suspend fun closed(layer: Layer): Throwable? {
        lock.locked { layer.isClosed = true }
        return withContext(NonCancellable) {
            val failure = attempted { layer.provider.close() }.exceptionOrNull()
            layer.parent?.release()
            failure
        }
    }
}
