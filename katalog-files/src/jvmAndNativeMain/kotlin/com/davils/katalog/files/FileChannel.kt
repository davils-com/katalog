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
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.toResult
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * An open file, the counterpart of `java.nio.channels.FileChannel`, opened by [LocalFiles.open].
 *
 * Reads and writes are positional, so that coroutines may share one channel without a cursor between them; a channel
 * opened with [OpenOption.Append] writes every call at the end of the file whatever position it is given. Every
 * operation suspends while it runs in the context of its [LocalFiles] and returns a [FilesResult]; an operation on a
 * closed channel fails with [FileError.Closed].
 *
 * The channel must be closed by its user. Closing it releases every [FileLock] it holds and waits for the operations
 * that run on it at that moment; closing it twice does nothing. It is safe to share between coroutines and threads.
 *
 * @property path the path the channel was opened at.
 * @since 2.0.0
 */
public class FileChannel internal constructor(
    public val path: FilePath,
    private val files: LocalFiles,
    handle: FileHandle,
    private val isAppending: Boolean,
) : AutoCloseable {
    private val lease = Lease(handle) { opened -> opened.close() }
    private val lock = guard()
    private val locks: MutableList<FileLock> = ArrayList()

    /**
     * Whether the channel is still open.
     *
     * @since 2.0.0
     */
    public val isOpen: Boolean get() = lease.isOpen

    /**
     * Reads bytes from [position] into [target], at most [length] of them.
     *
     * @param position where in the file the read starts; not negative.
     * @param target the array the bytes are read into.
     * @param offset where in [target] the first byte goes.
     * @param length how many bytes are read at most.
     * @return the number of bytes read, `-1` at the end of the file.
     * @throws IllegalArgumentException if the position is negative or the range lies outside [target].
     * @since 2.0.0
     */
    public suspend fun read(
        position: Long,
        target: ByteArray,
        offset: Int = 0,
        length: Int = target.size - offset,
    ): FilesResult<Int> {
        checkRange(position = position, size = target.size, offset = offset, length = length)
        return leased { handle ->
            handle.read(position = position, target = target, offset = offset, length = length)
        }
    }

    /**
     * Writes [length] bytes of [source] from [position], or at the end of the file for a channel opened with
     * [OpenOption.Append].
     *
     * @param position where in the file the write starts; not negative.
     * @param source the array the bytes come from.
     * @param offset where in [source] the first byte lies.
     * @param length how many bytes are written.
     * @return the number of bytes written, which may be fewer than [length]; [LocalFiles.writeBytes] writes them all.
     * @throws IllegalArgumentException if the position is negative or the range lies outside [source].
     * @since 2.0.0
     */
    public suspend fun write(
        position: Long,
        source: ByteArray,
        offset: Int = 0,
        length: Int = source.size - offset,
    ): FilesResult<Int> {
        checkRange(position = position, size = source.size, offset = offset, length = length)
        return leased { handle ->
            written(handle = handle, position = position, source = source, offset = offset, length = length)
        }
    }

    /**
     * Returns the length of the file in bytes.
     *
     * @return the length.
     * @since 2.0.0
     */
    public suspend fun size(): FilesResult<Long> = leased { handle -> handle.size() }

    /**
     * Cuts the file to [size] bytes; a file that is not longer stays as it is.
     *
     * @param size the length to cut to; not negative.
     * @return a success or the failure.
     * @throws IllegalArgumentException if the size is negative.
     * @since 2.0.0
     */
    public suspend fun truncate(size: Long): FilesResult<Unit> {
        require(size >= 0) { NEGATIVE_MESSAGE }
        return leased { handle -> handle.truncate(size) }
    }

    /**
     * Writes everything written so far through to the disk, the metadata as well if [isMetadata] is set; on macOS
     * through `F_FULLFSYNC`, so that it reaches the medium.
     *
     * @param isMetadata whether the metadata, such as the length and the times, is written through as well.
     * @return a success or the failure.
     * @since 2.0.0
     */
    public suspend fun force(isMetadata: Boolean = true): FilesResult<Unit> =
        leased { handle -> handle.sync(isMetadata) }

    /**
     * Returns the attributes of the open file, read from the file itself rather than from its path where the backend
     * can.
     *
     * @return the attributes.
     * @since 2.0.0
     */
    public suspend fun attributes(): FilesResult<FileAttributes> = leased { handle -> handle.attributes() }

    /**
     * Locks a range of the file, waiting up to [LocalFilesConfiguration.lockTimeout] for another holder.
     *
     * @param position where the range starts; not negative.
     * @param size how long the range is; [Long.MAX_VALUE] covers the rest of the file, however it grows.
     * @param isShared whether the lock is shared, which needs a channel opened for reading, or exclusive, which needs
     * one opened for writing.
     * @return the lock, or [FileError.Timeout] when another holder kept it for the whole wait.
     * @throws IllegalArgumentException if the position or the size is negative.
     * @since 2.0.0
     */
    public suspend fun lock(
        position: Long = 0,
        size: Long = Long.MAX_VALUE,
        isShared: Boolean = false
    ): FilesResult<FileLock> {
        val configuration = files.configuration
        val deadline = configuration.timeSource.markNow() + configuration.lockTimeout
        while (true) {
            val attempt = tryLock(position = position, size = size, isShared = isShared)
            val isWaiting = attempt is FilesResult.Success && attempt.value == null
            if (!isWaiting) return attempt.lockOrFailure()
            if (deadline.hasPassedNow()) return FileError.Timeout.failed().toResult(path)
            delay(configuration.lockPollInterval)
        }
    }

    /**
     * Locks a range of the file if no other holder keeps it.
     *
     * @param position where the range starts; not negative.
     * @param size how long the range is; [Long.MAX_VALUE] covers the rest of the file, however it grows.
     * @param isShared whether the lock is shared or exclusive.
     * @return the lock, or `null` when another holder, in this process or another, keeps a conflicting one.
     * @throws IllegalArgumentException if the position or the size is negative.
     * @since 2.0.0
     */
    public suspend fun tryLock(
        position: Long = 0,
        size: Long = Long.MAX_VALUE,
        isShared: Boolean = false
    ): FilesResult<FileLock?> {
        require(position >= 0 && size >= 0) { NEGATIVE_MESSAGE }
        val range = LockRange(position = position, size = size, isShared = isShared)
        return leased { handle -> locked(handle, range) }
    }

    /**
     * Closes the channel and releases its locks; closing it again does nothing.
     *
     * @since 2.0.0
     */
    override fun close() {
        val held = lock.locked { locks.toList().also { locks.clear() } }
        held.forEach { taken -> taken.dropped() }
        lease.close()
    }

    private suspend fun <T> leased(action: (FileHandle) -> Raw<T>): FilesResult<T> =
        withContext(files.configuration.context) { lease.leased(action) }.toResult(path)

    private fun written(handle: FileHandle, position: Long, source: ByteArray, offset: Int, length: Int): Raw<Int> {
        if (isAppending) return handle.append(source, offset, length)
        return handle.write(position = position, source = source, offset = offset, length = length)
    }

    private fun locked(handle: FileHandle, range: LockRange): Raw<FileLock?> = handle.attributes().then { attributes ->
        val key = attributes.key
        val claimed = LockTable.reserve(key, range).then { claimedOrNull(handle, key, range) }
        claimed.recoverLocked()
    }

    private fun claimedOrNull(handle: FileHandle, key: FileKey?, range: LockRange): Raw<FileLock?> {
        val taken = handle.tryLock(position = range.position, size = range.size, isShared = range.isShared)
        val held = (taken as? Raw.Ok)?.value
        if (held == null) key?.let { known -> LockTable.free(known, range) }
        return taken.then { found -> Raw.Ok(found?.let { registered(it, key, range) }) }
    }

    private fun registered(handle: LockHandle, key: FileKey?, range: LockRange,): FileLock {
        val created = FileLock(
            position = range.position,
            size = range.size,
            isShared = range.isShared,
            key = key,
            handle = handle,
            path = path,
        )
        lock.locked { locks.add(created) }
        return created
    }

    private fun Raw<FileLock?>.recoverLocked(): Raw<FileLock?> {
        val isLocked = this is Raw.Failed && error == FileError.Locked
        return NOT_LOCKED.takeIf { isLocked } ?: this
    }

    private fun FilesResult<FileLock?>.lockOrFailure(): FilesResult<FileLock> = when (this) {
        is FilesResult.Success -> FilesResult.Success(value ?: return FileError.Locked.failed().toResult(path))
        is FilesResult.Failure -> this
    }

    private fun checkRange(position: Long, size: Int, offset: Int, length: Int) {
        val isInside = offset >= 0 && length >= 0 && offset <= size - length
        require(position >= 0 && isInside) { RANGE_MESSAGE }
    }

    override fun toString(): String = "FileChannel(isOpen=$isOpen, isAppending=$isAppending)"

    private companion object {
        const val NEGATIVE_MESSAGE: String = "A position or size of a file is never negative"
        const val RANGE_MESSAGE: String = "The range lies outside the array or starts at a negative position"
        val NOT_LOCKED: Raw<FileLock?> = Raw.Ok(null)
    }
}
