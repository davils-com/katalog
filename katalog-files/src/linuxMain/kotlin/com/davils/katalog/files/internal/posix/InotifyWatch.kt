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

@file:OptIn(ExperimentalForeignApi::class, DavilsInternal::class)

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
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
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.concurrency.guard
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import platform.linux.IN_ATTRIB
import platform.linux.IN_CLOEXEC
import platform.linux.IN_CREATE
import platform.linux.IN_DELETE
import platform.linux.IN_DONT_FOLLOW
import platform.linux.IN_IGNORED
import platform.linux.IN_ISDIR
import platform.linux.IN_MODIFY
import platform.linux.IN_MOVED_FROM
import platform.linux.IN_MOVED_TO
import platform.linux.IN_NONBLOCK
import platform.linux.IN_ONLYDIR
import platform.linux.IN_Q_OVERFLOW
import platform.linux.inotify_add_watch
import platform.linux.inotify_init1
import platform.posix.EAGAIN
import platform.posix.POLLIN
import platform.posix.errno
import platform.posix.poll
import platform.posix.pollfd

private const val EVENT_HEADER: Int = 16
private const val BUFFER_SIZE: Int = 65_536
private const val MASK_OFFSET: Int = 4
private const val LENGTH_OFFSET: Int = 12
private const val ROOT_DEPTH: Int = 0

@DavilsPlatformBinding
internal class InotifyWatch private constructor(
    private val descriptor: Int,
    private val root: String,
    private val isRecursive: Boolean,
    private val limits: WatchLimits,
) : WatchHandle {
    private val lock = guard()
    private val directories = HashMap<Int, String>()
    private var isRootWatched: Boolean = true
    private val buffer = ByteArray(BUFFER_SIZE)

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> = when (lock.locked { isRootWatched }) {
        true -> read(timeoutMillis)
        false -> FileError.NotFound.failed()
    }

    private fun read(timeoutMillis: Long): Raw<List<WatchEvent>> {
        val ready = waited(timeoutMillis)
        if (ready <= 0) return Raw.Ok(emptyList())
        val read = LibcErrors.retried { platform.posix.read(descriptor, buffer.refTo(0), buffer.size.convert()) }
        val isIdle = read < 0 && errno == EAGAIN
        return when (read < 0) {
            true -> Raw.Ok(emptyList<WatchEvent>()).takeIf { isIdle } ?: LibcErrors.failed()
            false -> decoded(read.toInt())
        }
    }

    override fun close() {
        LibcIo.close(descriptor)
    }

    private fun waited(timeoutMillis: Long): Int = memScoped {
        val watched = alloc<pollfd>()
        watched.fd = descriptor
        watched.events = POLLIN.convert()
        poll(watched.ptr, 1u, timeoutMillis.toInt())
    }

    private fun decoded(length: Int): Raw<List<WatchEvent>> {
        val events = ArrayList<WatchEvent>()
        var offset = 0
        var outcome = done
        while (offset + EVENT_HEADER <= length && outcome is Raw.Ok) {
            val watch = WatchRecords.littleEndian(buffer, offset)
            val mask = WatchRecords.littleEndian(buffer, offset + MASK_OFFSET)
            val nameLength = WatchRecords.littleEndian(buffer, offset + LENGTH_OFFSET)
            val name = buffer.decodeToString(
                startIndex = offset + EVENT_HEADER,
                endIndex = offset + EVENT_HEADER + nameLength,
            )
            outcome = recorded(events, watch, mask, name.trimEnd(Char.MIN_VALUE))
            offset += EVENT_HEADER + nameLength
        }
        val isOverflowing = events.size > limits.capacity
        val overflowEvent = WatchRecords.overflow(root)
        val overflow = overflowEvent?.let(::listOf).takeIf { isOverflowing }
        return outcome.map { overflow ?: events }
    }

    private fun recorded(events: MutableList<WatchEvent>, watch: Int, mask: Int, name: String): Raw<Unit> {
        if (mask and IN_Q_OVERFLOW != 0) WatchRecords.overflow(root)?.let(events::add)
        if (mask and IN_IGNORED != 0) dropped(watch)
        val directory = lock.locked { directories[watch] } ?: return done
        val event = eventOf(directory, mask, name)
        event?.let(events::add)
        val isEntered = isRecursive && event is WatchEvent.Created && mask and IN_ISDIR != 0
        return when (isEntered) {
            true -> entered(WatchRecords.childOf(directory, name))
            false -> done
        }
    }

    private fun entered(directory: String): Raw<Unit> =
        registeredTree(directory, depth = 1).recover(FileError.NotFound) { done }

    private fun dropped(watch: Int) {
        lock.locked {
            if (directories.remove(watch) == root) isRootWatched = false
        }
    }

    private fun eventOf(directory: String, mask: Int, name: String): WatchEvent? {
        val isCreated = mask and (IN_CREATE or IN_MOVED_TO) != 0
        val isDeleted = mask and (IN_DELETE or IN_MOVED_FROM) != 0
        val isModified = mask and (IN_MODIFY or IN_ATTRIB) != 0
        val hasName = name.isNotEmpty()
        return WatchRecords.created(directory, name).takeIf { isCreated && hasName }
            ?: WatchRecords.deleted(directory, name).takeIf { isDeleted && hasName }
            ?: WatchRecords.modified(directory, name).takeIf { isModified && hasName }
    }

    private fun registeredTree(start: String, depth: Int): Raw<Unit> {
        val pending = ArrayDeque(listOf(start to depth))
        var outcome = done
        while (outcome is Raw.Ok && pending.isNotEmpty()) {
            val [directory, level] = pending.removeFirst()
            val isRoot = level == ROOT_DEPTH
            val registered = registered(directory, isRoot)
            if (isRecursive && registered is Raw.Ok) {
                pending.addAll(
                    subdirectories(directory).map { child -> child to level + 1 },
                )
            }
            outcome = registered.takeIf { isRoot } ?: registered.recoverVanished(::rootChecked)
        }
        return outcome
    }

    private fun rootChecked(): Raw<Unit> = LinuxEntries.openDirectory(root).map { opened -> LibcIo.close(opened) }

    private fun registered(directory: String, isRoot: Boolean): Raw<Unit> {
        val isFull = lock.locked { directories.size >= limits.maxDirectories }
        if (isFull) return FileError.LimitExceeded.failed()
        val follow = IN_DONT_FOLLOW.takeUnless { isRoot } ?: 0
        val watch = inotify_add_watch(descriptor, directory, (MASK or follow).convert())
        val isAdded = watch >= 0
        if (isAdded) lock.locked { directories[watch] = directory }
        return done.takeIf { isAdded } ?: LibcErrors.failed()
    }

    private fun subdirectories(directory: String): List<String> {
        val opened = LinuxEntries.openDirectory(directory)
        val names = opened.then { handle ->
            try {
                LinuxEntries.names(handle, limits.maxListEntries).map { found ->
                    found.filter { name -> isDirectory(handle, name) }
                }
            } finally {
                LibcIo.close(handle)
            }
        }
        val found = (names as? Raw.Ok)?.value.orEmpty()
        return found.map { name -> WatchRecords.childOf(directory, name) }
    }

    private fun isDirectory(handle: Int, name: String): Boolean {
        val stat = LinuxEntries.statAt(handle, name, isFollowingLinks = false)
        return (stat as? Raw.Ok)?.value?.type == FileType.Directory
    }

    companion object {
        private const val MASK: Int =
            IN_CREATE or IN_DELETE or IN_MODIFY or IN_ATTRIB or IN_MOVED_FROM or IN_MOVED_TO or IN_ONLYDIR

        fun opened(path: String, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle> {
            val descriptor = inotify_init1(IN_NONBLOCK or IN_CLOEXEC)
            if (descriptor < 0) return LibcErrors.failed()
            val watch = InotifyWatch(descriptor, path, isRecursive, limits)
            val registered = watch.registeredTree(path, depth = ROOT_DEPTH)
            if (registered is Raw.Failed) watch.close()
            return registered.map { watch }
        }
    }
}
