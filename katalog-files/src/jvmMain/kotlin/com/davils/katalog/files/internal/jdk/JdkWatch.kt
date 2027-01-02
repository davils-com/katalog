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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.recoverVanished
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.toFilePath
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.concurrency.guard
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.util.concurrent.TimeUnit
import java.nio.file.WatchEvent as NioWatchEvent

@DavilsPlatformBinding
internal class JdkWatch private constructor(
    private val service: WatchService,
    private val root: Path,
    private val isRecursive: Boolean,
    private val limits: WatchLimits,
) : WatchHandle {
    private val lock = guard()
    private val directories = HashMap<WatchKey, Path>()
    private var isRootWatched: Boolean = true

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> = JdkFailures.attemptedRaw {
        service.poll(timeoutMillis, TimeUnit.MILLISECONDS)?.let(::polled) ?: idle()
    }

    override fun close() {
        JdkFailures.attempted { service.close() }
    }

    private fun idle(): Raw<List<WatchEvent>> {
        val isWatched = lock.locked { isRootWatched }
        return NOTHING.takeIf { isWatched } ?: FileError.NotFound.failed()
    }

    private fun polled(key: WatchKey): Raw<List<WatchEvent>> {
        val directory = lock.locked { directories[key] } ?: return NOTHING
        val events = key.pollEvents()
        if (!key.reset()) dropped(key)
        return decoded(directory, events)
    }

    private fun dropped(key: WatchKey) {
        lock.locked {
            if (directories.remove(key) == root) isRootWatched = false
        }
    }

    private fun decoded(directory: Path, events: List<NioWatchEvent<*>>): Raw<List<WatchEvent>> {
        val isOverflowing =
            events.size > limits.capacity || events.any { it.kind() == StandardWatchEventKinds.OVERFLOW }
        if (isOverflowing) return Raw.Ok(listOf(WatchEvent.Overflow(directory.toFilePath())))
        val decoded = events.mapNotNull { event -> eventOf(directory, event) }
        val created = decoded.filterIsInstance<WatchEvent.Created>()
        val registered = created.fold(done) { outcome, event ->
            outcome.then { registeredIfDirectory(event) }
        }
        return registered.map { decoded }
    }

    private fun registeredIfDirectory(event: WatchEvent.Created): Raw<Unit> {
        val path = Path.of(event.path.toString())
        val isEntered = isRecursive && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
        if (!isEntered) return done
        return registeredTree(path).recover(FileError.NotFound) { done }
    }

    private fun eventOf(directory: Path, event: NioWatchEvent<*>): WatchEvent? {
        val name = event.context() as? Path ?: return null
        val path = directory.resolve(name).toFilePath()
        return EVENTS[event.kind()]?.invoke(path)
    }

    private fun registeredTree(start: Path): Raw<Unit> {
        val pending = ArrayDeque(listOf(start))
        var outcome = done
        while (outcome is Raw.Ok && pending.isNotEmpty()) {
            val directory = pending.removeFirst()
            val isPresent = { Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) }
            val entered = RefusedDirectories.entered(isPresent) { entered(directory, pending) }
            outcome = entered.takeIf { directory == root } ?: entered.recoverVanished(::rootChecked)
        }
        return outcome
    }

    private fun entered(directory: Path, pending: MutableList<Path>): Raw<Unit> = JdkFailures.attemptedRaw {
        registered(directory).map { if (isRecursive) pending.addAll(subdirectories(directory)) }
    }

    private fun rootChecked(): Raw<Unit> = done.takeIf { Files.isDirectory(root) } ?: FileError.NotFound.failed()

    private fun registered(directory: Path): Raw<Unit> {
        val isFull = lock.locked { directories.size >= limits.maxDirectories }
        if (isFull) return FileError.LimitExceeded.failed()
        val key = directory.register(service, *KINDS)
        lock.locked { directories[key] = directory }
        return done
    }

    private fun subdirectories(directory: Path): List<Path> = Files.newDirectoryStream(directory).use { entries ->
        val found = ArrayList<Path>()
        val iterator = entries.iterator()
        while (found.size < limits.maxListEntries && iterator.hasNext()) {
            val entry = iterator.next()
            if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) found.add(entry)
        }
        found
    }

    companion object {
        private val NOTHING: Raw<List<WatchEvent>> = Raw.Ok(emptyList())
        private val EVENTS: Map<NioWatchEvent.Kind<*>, (FilePath) -> WatchEvent> = mapOf(
            StandardWatchEventKinds.ENTRY_CREATE to { path -> WatchEvent.Created(path) },
            StandardWatchEventKinds.ENTRY_DELETE to { path -> WatchEvent.Deleted(path) },
            StandardWatchEventKinds.ENTRY_MODIFY to { path -> WatchEvent.Modified(path) },
        )
        private val KINDS: Array<NioWatchEvent.Kind<Path>> = arrayOf(
            StandardWatchEventKinds.ENTRY_CREATE,
            StandardWatchEventKinds.ENTRY_DELETE,
            StandardWatchEventKinds.ENTRY_MODIFY,
        )

        fun opened(directory: Path, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> {
            val isDirectory = Files.isDirectory(directory)
            if (!isDirectory) return FileError.NotDirectory.failed()
            val watch = JdkWatch(
                service = directory.fileSystem.newWatchService(),
                root = directory,
                isRecursive = isRecursive,
                limits = limits,
            )
            val registered = watch.registeredTree(directory)
            if (registered is Raw.Failed) watch.close()
            return registered.map { watch }
        }
    }
}
