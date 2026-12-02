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

package com.davils.katalog.local.internal.watch

import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.posix.JdkFailures
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchEvent
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@DavilsPlatformBinding
internal class JdkWatchServiceApi private constructor(private val root: Path, private val service: WatchService) :
    WatchServiceApi {
    private val keys = ConcurrentHashMap<Long, WatchKey>()
    private val tokens = ConcurrentHashMap<WatchKey, Long>()
    private val next = AtomicLong(0)

    override fun register(names: List<String>): HostResult<Long> = JdkFailures.attempted {
        val directory = pathOf(names)
        require(Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS))
        val key = directory.register(
            service,
            StandardWatchEventKinds.ENTRY_CREATE,
            StandardWatchEventKinds.ENTRY_DELETE,
            StandardWatchEventKinds.ENTRY_MODIFY,
        )
        tokens.getOrPut(key) { next.incrementAndGet().also { token -> keys[token] = key } }
    }

    override fun cancel(token: Long) {
        keys.remove(token)?.let { key ->
            tokens.remove(key)
            key.cancel()
        }
    }

    override fun subdirectories(names: List<String>, limit: Int): HostResult<List<String>> = JdkFailures.attempted {
        Files.newDirectoryStream(pathOf(names)).use { entries ->
            val found = ArrayList<String>()
            val iterator = entries.iterator()
            while (found.size < limit && iterator.hasNext()) {
                val entry = iterator.next()
                if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) found.add(entry.fileName.toString())
            }
            found
        }
    }

    override fun isDirectory(names: List<String>): Boolean = Files.isDirectory(pathOf(names), LinkOption.NOFOLLOW_LINKS)

    override fun poll(timeoutMillis: Long): HostResult<WatchSignal?> = JdkFailures.attempted {
        service.poll(timeoutMillis, TimeUnit.MILLISECONDS)?.let(::signalOf)
    }

    override fun close() {
        JdkFailures.attempted { service.close() }
    }

    private fun signalOf(key: WatchKey): WatchSignal {
        val events = key.pollEvents().map(::eventOf)
        val isValid = key.reset()
        return WatchSignal(token = tokens[key] ?: 0, events = events, isValid = isValid)
    }

    private fun eventOf(event: WatchEvent<*>): RawWatchEvent {
        val kind = kinds[event.kind()] ?: RawWatchEvent.Kind.Overflow
        return RawWatchEvent(kind = kind, name = (event.context() as? Path)?.toString())
    }

    private fun pathOf(names: List<String>): Path = names.fold(root) { path, name -> path.resolve(name) }

    companion object {
        private val kinds: Map<WatchEvent.Kind<*>, RawWatchEvent.Kind> = mapOf(
            StandardWatchEventKinds.ENTRY_CREATE to RawWatchEvent.Kind.Created,
            StandardWatchEventKinds.ENTRY_DELETE to RawWatchEvent.Kind.Deleted,
            StandardWatchEventKinds.ENTRY_MODIFY to RawWatchEvent.Kind.Modified,
        )

        fun open(root: Path): HostResult<WatchServiceApi> = JdkFailures.attempted {
            JdkWatchServiceApi(root, root.fileSystem.newWatchService())
        }
    }
}
