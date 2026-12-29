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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class PolledWatch private constructor(
    private val backend: FileBackend,
    private val root: FilePath,
    private val isRecursive: Boolean,
    private val limits: WatchLimits,
    private val sleeper: (Long) -> Unit,
    private val interval: Duration,
) : WatchHandle {
    private val lock = guard()
    private var known: Map<FilePath, EntryState> = emptyMap()
    private var isClosed: Boolean = false
    private var lastScan: TimeMark = TimeSource.Monotonic.markNow()

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> {
        val isOpen = lock.locked { !isClosed }
        if (!isOpen) return FileError.Closed.failed()
        sleeper(timeoutMillis)
        return scannedIfDue()
    }

    override fun close() {
        lock.locked { isClosed = true }
    }

    private fun scannedIfDue(): Raw<List<WatchEvent>> {
        val isDue = lock.locked {
            val isElapsed = lastScan.elapsedNow() >= interval
            if (isElapsed) lastScan = TimeSource.Monotonic.markNow()
            isElapsed
        }
        if (!isDue) return Raw.Ok(emptyList())
        return snapshot().map { current ->
            val previous = lock.locked { known.also { known = current } }
            changes(previous, current)
        }
    }

    private fun changes(previous: Map<FilePath, EntryState>, current: Map<FilePath, EntryState>): List<WatchEvent> {
        val appeared = current.keys - previous.keys
        val vanished = previous.keys - current.keys
        val moves = movesOf(previous = previous, current = current, appeared = appeared, vanished = vanished)
        val movedFrom = moves.mapTo(HashSet()) { [from, _] -> from }
        val movedTo = moves.mapTo(HashSet()) { [_, to] -> to }
        val created = (appeared - movedTo).sorted().map { path -> WatchEvent.Created(path) }
        val deleted = (vanished - movedFrom).sorted().map { path -> WatchEvent.Deleted(path) }
        val moved = moves.map { [from, to] -> WatchEvent.Moved(from = from, path = to) }
        val changed = current.filter { [path, state] -> previous[path]?.let { before -> before != state } == true }
        val modified = changed.keys.sorted().map { path -> WatchEvent.Modified(path) }
        val events = buildList {
            addAll(created)
            addAll(deleted)
            addAll(moved)
            addAll(modified)
        }
        val isOverflowing = events.size > limits.capacity
        return listOf(WatchEvent.Overflow(root)).takeIf { isOverflowing } ?: events
    }

    private fun movesOf(
        previous: Map<FilePath, EntryState>,
        current: Map<FilePath, EntryState>,
        appeared: Set<FilePath>,
        vanished: Set<FilePath>,
    ): List<Pair<FilePath, FilePath>> {
        val arrivals = appeared
            .groupBy { path -> current.getValue(path).key }
            .filter { [key, paths] -> key != null && paths.size == 1 }
        val departures = vanished
            .groupBy { path -> previous.getValue(path).key }
            .filter { [key, paths] -> key != null && paths.size == 1 }
        val moves = departures.mapNotNull { [key, paths] ->
            arrivals[key]?.let { found -> paths.single() to found.single() }
        }
        return moves.sortedBy { [_, to] -> to }
    }

    private fun snapshot(): Raw<Map<FilePath, EntryState>> = backend.openDirectory(root).then { opened ->
        val states = HashMap<FilePath, EntryState>()
        val pending = ArrayDeque(listOf(root to opened))
        var outcome: Raw<Unit> = done
        var directories = 0
        while (outcome is Raw.Ok && pending.isNotEmpty()) {
            val [path, directory] = pending.removeFirst()
            directories++
            val isFull = directories > limits.maxDirectories
            outcome = directory.using { handle ->
                val scanned = FileError.LimitExceeded.failed().takeIf { isFull }
                    ?: scanned(path = path, directory = handle, states = states, pending = pending)
                scanned.takeIf { path == root } ?: scanned.recoverVanished { done }
            }
        }
        pending.forEach { [_, directory] -> directory.close() }
        outcome.map { states }
    }

    private fun scanned(
        path: FilePath,
        directory: DirectoryHandle,
        states: MutableMap<FilePath, EntryState>,
        pending: ArrayDeque<Pair<FilePath, DirectoryHandle>>,
    ): Raw<Unit> = directory.names(limits.maxListEntries).map { names ->
        names.forEach { name ->
            val read = directory.attributes(name, isFollowingLinks = false)
            val found = read.valueOrNull()
            val child = path.resolve(name)
            found?.let { attributes ->
                states[child] = EntryState(
                    type = attributes.type,
                    size = attributes.size,
                    lastModified = attributes.lastModified,
                    key = attributes.key,
                )
            }
            val isDescended = isRecursive && found?.isDirectory == true
            if (isDescended) {
                val opened = directory.openDirectory(name, isFollowingLinks = false)
                opened.valueOrNull()?.let { handle -> pending.add(child to handle) }
            }
        }
    }

    companion object {
        val SCAN_INTERVAL: Duration = 500.milliseconds

        fun opened(
            backend: FileBackend,
            path: FilePath,
            isRecursive: Boolean,
            limits: WatchLimits,
            interval: Duration = SCAN_INTERVAL,
            sleeper: (Long) -> Unit,
        ): Raw<WatchHandle> {
            val watch = PolledWatch(
                backend = backend,
                root = path,
                isRecursive = isRecursive,
                limits = limits,
                sleeper = sleeper,
                interval = interval,
            )
            return watch.snapshot().map { first ->
                watch.known = first
                watch
            }
        }
    }
}
