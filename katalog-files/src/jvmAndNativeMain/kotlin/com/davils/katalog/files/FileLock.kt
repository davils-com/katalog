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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.LockHandle
import com.davils.katalog.files.internal.disk.LockRange
import com.davils.katalog.files.internal.disk.LockTable
import com.davils.katalog.files.internal.disk.OnceRelease
import com.davils.katalog.files.internal.disk.orThrow

/**
 * A lock on a range of a file, taken by [FileChannel.lock] or [FileChannel.tryLock] and held until [release], [close]
 * or the closing of its channel.
 *
 * @since 2.0.0
 */
public class FileLock internal constructor(
    private val range: LockRange,
    private val key: FileKey?,
    private val handle: LockHandle,
    private val path: FilePath,
) : AutoCloseable {
    private val once = OnceRelease()

    /**
     * The first position of the range.
     *
     * @since 2.0.0
     */
    public val position: Long get() = range.position

    /**
     * The length of the range.
     *
     * @since 2.0.0
     */
    public val size: Long get() = range.size

    /**
     * Whether the lock may overlap other shared locks.
     *
     * @since 2.0.0
     */
    public val isShared: Boolean get() = range.isShared

    /**
     * Whether the lock is still held.
     *
     * @since 2.0.0
     */
    public val isValid: Boolean get() = !once.isReleased

    /**
     * Releases the lock; releasing it again changes nothing.
     *
     * @throws FileException if the operating system refuses to release it, with [FileOperation.Lock].
     * @since 2.0.0
     */
    public fun release() {
        if (!once.claim()) return
        key?.let { known -> LockTable.free(known, range) }
        handle.release().orThrow(path, FileOperation.Lock)
    }

    /**
     * Releases the lock, as [release] does.
     *
     * @throws FileException if the operating system refuses to release it, with [FileOperation.Lock].
     * @since 2.0.0
     */
    override fun close() {
        release()
    }

    internal fun dropped() {
        if (once.claim()) key?.let { known -> LockTable.free(known, range) }
    }

    override fun toString(): String = "FileLock(position=$position, size=$size, isShared=$isShared, isValid=$isValid)"
}
