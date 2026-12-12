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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.FileHandle
import com.davils.katalog.files.internal.disk.Lease
import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.LockRange
import com.davils.katalog.files.internal.disk.LockTable
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.orThrow
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import com.davils.kore.core.size.DataSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration

private const val NEGATIVE_MESSAGE: String = "A position or size of a file is never negative"
private const val RANGE_MESSAGE: String = "The range lies outside the array or starts at a negative position"
private const val TIMEOUT_MESSAGE: String = "A timeout of a lock is positive"
private val NOT_LOCKED: Raw<FileLock?> = Raw.Ok(null)

/**
 * An open file of a [Disk], returned by [DiskFile.open], the counterpart of `java.nio.channels.FileChannel`: it reads
 * and writes at positions, cuts and flushes the file and locks ranges of it.
 *
 * A channel holds a handle of the operating system until [close]; open it with `use`. Every operation suspends and
 * runs in [DiskConfiguration.context] of its disk; an operation after [close] fails with [FileError.Closed], and an
 * operation that runs while the channel closes completes first. Closing a channel releases its locks. A channel is
 * safe to share between coroutines, but concurrent reads and writes at overlapping positions see each other in no
 * particular order.
 *
 * @since 2.0.0
 */
public class FileChannel internal constructor(
    private val spot: Spot,
    handle: FileHandle,
    private val isAppending: Boolean,
) : AutoCloseable {
    private val lease = Lease(handle) { opened -> opened.close() }
    private val lock = guard()
    private val locks: MutableList<FileLock> = ArrayList()

    /**
     * The path the channel was opened with.
     *
     * @since 2.0.0
     */
    public val path: FilePath get() = spot.path

    /**
     * Whether the channel is still open.
     *
     * @since 2.0.0
     */
    public val isOpen: Boolean get() = lease.isOpen

    /**
     * Reads at most [length] bytes from the position [at] into [into], starting at [offset].
     *
     * @param at the position in the file to read from.
     * @param into the array to read into.
     * @param offset the first index of [into] to fill.
     * @param length the most bytes to read.
     * @return the number of bytes read, or `-1` when [at] lies at or beyond the end of the file.
     * @throws IllegalArgumentException if the range lies outside [into] or [at] is negative.
     * @throws FileException if the read fails, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun read(at: Long, into: ByteArray, offset: Int = 0, length: Int = into.size - offset): Int {
        checkRange(position = at, size = into.size, offset = offset, length = length)
        return leased { handle -> handle.read(position = at, target = into, offset = offset, length = length) }
    }

    /**
     * Writes [length] bytes of [from], starting at [offset], at the position [at], or at the end of the file for a
     * channel opened with `append()`.
     *
     * @param at the position in the file to write at; ignored when appending.
     * @param from the array to write from.
     * @param offset the first index of [from] to write.
     * @param length the number of bytes to write.
     * @return the number of bytes written, which may be fewer than [length].
     * @throws IllegalArgumentException if the range lies outside [from] or [at] is negative.
     * @throws FileException if the write fails, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun write(at: Long, from: ByteArray, offset: Int = 0, length: Int = from.size - offset): Int {
        checkRange(position = at, size = from.size, offset = offset, length = length)
        return leased { handle ->
            written(handle = handle, position = at, source = from, offset = offset, length = length)
        }
    }

    /**
     * Returns the length of the file now.
     *
     * @return the length.
     * @throws FileException if the length cannot be read, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun size(): DataSize = DataSize(leased { handle -> handle.size() })

    /**
     * Cuts the file to [size]; a file shorter than that is left as it is.
     *
     * @param size the new length.
     * @throws FileException if the file cannot be cut, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun truncate(size: DataSize) {
        leased { handle -> handle.truncate(size.bytes) }
    }

    /**
     * Flushes what was written to the storage device, the counterpart of `fsync` and `FileChannel.force`.
     *
     * @param metadata whether the attributes of the file are flushed as well, not only its content.
     * @throws FileException if the file cannot be flushed, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun sync(metadata: Boolean = true) {
        leased { handle -> handle.sync(metadata) }
    }

    /**
     * Returns what the operating system knows about the open file.
     *
     * @return the information.
     * @throws FileException if it cannot be read, with [FileOperation.Open].
     * @since 2.0.0
     */
    public suspend fun info(): FileInfo = FileInfo(leased { handle -> handle.attributes() })

    /**
     * Locks the range of [size] bytes from [at], waiting while another holder keeps an overlapping lock, at most for
     * [timeout].
     *
     * A lock is advisory on POSIX and mandatory on Windows; it is held for the process and also keeps other channels
     * of the same process out. Every wait is bounded: polling every [LockPolicy.pollInterval] of the disk.
     *
     * @param at the first position of the range.
     * @param size the length of the range; the default reaches to every future end of the file.
     * @param shared whether the lock may overlap other shared locks, for readers.
     * @param timeout how long to wait at most; [LockPolicy.timeout] of the disk by default.
     * @return the lock, released by [FileLock.release] or [close].
     * @throws IllegalArgumentException if [at] or [size] is negative or [timeout] is not positive.
     * @throws FileException if another holder kept the lock for [timeout], with [FileError.Timeout] and
     * [FileOperation.Lock], or if the lock fails.
     * @since 2.0.0
     */
    public suspend fun lock(
        at: Long = 0,
        size: Long = Long.MAX_VALUE,
        shared: Boolean = false,
        timeout: Duration = spot.disk.configuration.locks.timeout,
    ): FileLock {
        require(timeout.isPositive()) { TIMEOUT_MESSAGE }
        val configuration = spot.disk.configuration
        val deadline = configuration.timeSource.markNow() + timeout
        var taken = tryLock(at = at, size = size, shared = shared)
        while (taken == null && deadline.hasNotPassedNow()) {
            delay(configuration.locks.pollInterval)
            taken = tryLock(at = at, size = size, shared = shared)
        }
        return taken ?: throw FileException(
            error = FileError.Timeout,
            path = path,
            operation = FileOperation.Lock,
            systemCode = null,
        )
    }

    /**
     * Locks the range of [size] bytes from [at] if no other holder keeps an overlapping lock, without waiting.
     *
     * @param at the first position of the range.
     * @param size the length of the range; the default reaches to every future end of the file.
     * @param shared whether the lock may overlap other shared locks, for readers.
     * @return the lock, or `null` when another holder keeps an overlapping lock.
     * @throws IllegalArgumentException if [at] or [size] is negative.
     * @throws FileException if the lock fails for another reason, with [FileOperation.Lock].
     * @since 2.0.0
     */
    public suspend fun tryLock(at: Long = 0, size: Long = Long.MAX_VALUE, shared: Boolean = false): FileLock? {
        require(at >= 0 && size >= 0) { NEGATIVE_MESSAGE }
        val range = LockRange(position = at, size = size, isShared = shared)
        return withContext(spot.disk.configuration.context) { lease.leased { handle -> locked(handle, range) } }
            .orThrow(path, FileOperation.Lock)
    }

    /**
     * Releases the locks of the channel and closes it; closing it again changes nothing.
     *
     * @since 2.0.0
     */
    override fun close() {
        val held = lock.locked { locks.toList().also { locks.clear() } }
        held.forEach { taken -> taken.dropped() }
        lease.close()
    }

    private suspend fun <T> leased(action: (FileHandle) -> Raw<T>): T =
        withContext(spot.disk.configuration.context) { lease.leased(action) }.orThrow(path, FileOperation.Open)

    private fun written(handle: FileHandle, position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (isAppending) return handle.append(source, offset, length)
        return handle.write(position = position, source = source, offset = offset, length = length)
    }

    private fun locked(handle: FileHandle, range: LockRange): Raw<FileLock?> = handle.attributes().then { attributes ->
        val key = attributes.key
        val claimed = LockTable.reserve(key, range).then { claimedOrNull(handle, key, range) }
        val isLocked = claimed is Raw.Failed && claimed.error == FileError.Locked
        NOT_LOCKED.takeIf { isLocked } ?: claimed
    }

    private fun claimedOrNull(handle: FileHandle, key: FileKey?, range: LockRange): Raw<FileLock?> {
        val taken = handle.tryLock(position = range.position, size = range.size, isShared = range.isShared)
        val held = (taken as? Raw.Ok)?.value
        if (held == null) key?.let { known -> LockTable.free(known, range) }
        return taken.then { found -> Raw.Ok(found?.let { registered(it, key, range) }) }
    }

    private fun registered(handle: LockHandle, key: FileKey?, range: LockRange): FileLock {
        val created = FileLock(range = range, key = key, handle = handle, path = path)
        lock.locked { locks.add(created) }
        return created
    }

    private fun checkRange(position: Long, size: Int, offset: Int, length: Int) {
        val isInside = offset >= 0 && length >= 0 && offset <= size - length
        require(position >= 0 && isInside) { RANGE_MESSAGE }
    }

    override fun toString(): String = "FileChannel(isOpen=$isOpen, isAppending=$isAppending)"
}
