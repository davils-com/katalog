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

package com.davils.katalog.files.internal.jni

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
import com.davils.katalog.files.internal.posix.PosixEntries
import com.davils.katalog.files.internal.posix.PosixIo
import com.davils.katalog.files.internal.posix.WatchRecords
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.concurrency.guard

private const val EVENT_HEADER: Int = 16
private const val BUFFER_SIZE: Int = 65_536
private const val MASK_OFFSET: Int = 4
private const val LENGTH_OFFSET: Int = 12
private const val ROOT_DEPTH: Int = 0
private const val IN_MODIFY: Int = 0x2
private const val IN_ATTRIB: Int = 0x4
private const val IN_MOVED_FROM: Int = 0x40
private const val IN_MOVED_TO: Int = 0x80
private const val IN_CREATE: Int = 0x100
private const val IN_DELETE: Int = 0x200
private const val IN_Q_OVERFLOW: Int = 0x4000
private const val IN_IGNORED: Int = 0x8000
private const val IN_ONLYDIR: Int = 0x1000000
private const val IN_DONT_FOLLOW: Int = 0x2000000
private const val IN_ISDIR: Int = 0x40000000
private const val MASK: Int =
    IN_CREATE or IN_DELETE or IN_MODIFY or IN_ATTRIB or IN_MOVED_FROM or IN_MOVED_TO or IN_ONLYDIR

@DavilsPlatformBinding
internal class InotifyWatch private constructor(
    private val platform: PosixPlatform,
    private val entries: PosixEntries,
    private val io: PosixIo,
    private val handle: Long,
    private val root: String,
    private val isRecursive: Boolean,
    private val limits: WatchLimits,
) : WatchHandle {
    private val lock = guard()
    private val directories = HashMap<Int, String>()
    private var isRootWatched: Boolean = true
    private val buffer = DirectBytes.allocated(BUFFER_SIZE)

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> = when (lock.locked { isRootWatched }) {
        true -> read(timeoutMillis)
        false -> FileError.NotFound.failed()
    }

    private fun read(timeoutMillis: Long): Raw<List<WatchEvent>> {
        val timeout = timeoutMillis.coerceIn(minimumValue = 0, maximumValue = Int.MAX_VALUE.toLong()).toInt()
        val ready = platform.retried { InotifyNative.poll(handle, timeout) }
        val read = platform.retried { InotifyNative.read(handle, buffer, BUFFER_SIZE) }.takeIf { ready > 0 } ?: ready
        val isIdle = read == 0L || platform.codeOf(read) == platform.errnos.again
        return when (read < 0 && !isIdle) {
            true -> platform.failed(read)
            false -> decoded(read.coerceAtLeast(0).toInt())
        }
    }

    override fun close() {
        val _ = PosixIoNative.close(handle)
    }

    private fun decoded(length: Int): Raw<List<WatchEvent>> {
        val bytes = DirectBytes.bytesOf(buffer, length)
        val events = ArrayList<WatchEvent>()
        var offset = 0
        var outcome = done
        while (offset + EVENT_HEADER <= length && outcome is Raw.Ok) {
            val watch = WatchRecords.littleEndian(bytes, offset)
            val mask = WatchRecords.littleEndian(bytes, offset + MASK_OFFSET)
            val nameLength = WatchRecords.littleEndian(bytes, offset + LENGTH_OFFSET)
            val name = bytes.decodeToString(
                startIndex = offset + EVENT_HEADER,
                endIndex = offset + EVENT_HEADER + nameLength,
            )
            outcome = recorded(events = events, watch = watch, mask = mask, name = name.trimEnd(Char.MIN_VALUE))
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

    private fun rootChecked(): Raw<Unit> = entries.openDirectory(root).map { opened -> io.close(opened) }

    private fun registered(directory: String, isRoot: Boolean): Raw<Unit> {
        val isFull = lock.locked { directories.size >= limits.maxDirectories }
        if (isFull) return FileError.LimitExceeded.failed()
        val follow = IN_DONT_FOLLOW.takeUnless { isRoot } ?: 0
        val text = DirectText.utf8(directory)
        val added = {
            InotifyNative.add(
                handle = handle,
                path = text.buffer,
                length = text.length,
                mask = MASK or follow,
            )
        }
        return platform.checked(added) { watch ->
            lock.locked { directories[watch.toInt()] = directory }
        }
    }

    private fun subdirectories(directory: String): List<String> {
        val opened = entries.openDirectory(directory)
        val names = opened.then { descriptor ->
            try {
                entries.names(directory = descriptor, limit = limits.maxListEntries).map { found ->
                    found.filter { name -> isDirectory(descriptor, name) }
                }
            } finally {
                io.close(descriptor)
            }
        }
        val found = (names as? Raw.Ok)?.value.orEmpty()
        return found.map { name -> WatchRecords.childOf(directory, name) }
    }

    private fun isDirectory(descriptor: Int, name: String): Boolean {
        val stat = entries.statAt(descriptor, name, isFollowingLinks = false)
        val found = (stat as? Raw.Ok)?.value
        return found?.type == FileType.Directory
    }

    companion object {
        fun opened(
            platform: PosixPlatform,
            entries: PosixEntries,
            io: PosixIo,
        ): (String, Boolean, WatchLimits) -> Raw<WatchHandle> = { path, isRecursive, limits ->
            platform.checked({ InotifyNative.open() }) { handle -> handle }.then { handle ->
                val watch = InotifyWatch(
                    platform = platform,
                    entries = entries,
                    io = io,
                    handle = handle,
                    root = path,
                    isRecursive = isRecursive,
                    limits = limits,
                )
                val registered = watch.registeredTree(path, depth = ROOT_DEPTH)
                if (registered is Raw.Failed) watch.close()
                registered.map { watch }
            }
        }
    }
}
