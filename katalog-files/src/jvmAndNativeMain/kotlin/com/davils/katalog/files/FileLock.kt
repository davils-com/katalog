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
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.toResult

/**
 * A lock of a range of a file, the counterpart of `java.nio.channels.FileLock`, taken by [FileChannel.lock] or
 * [FileChannel.tryLock].
 *
 * A lock is held for the whole process: two channels of one process on the same file never hold conflicting locks,
 * because a table of the process, the one global state of Katalog, refuses the second before the operating system is
 * asked. It is released by [release], by closing its channel or by the end of the process; releasing it twice does
 * nothing. It is safe to share between threads.
 *
 * @property position where the range starts, in bytes.
 * @property size how long the range is, in bytes; [Long.MAX_VALUE] covers the rest of the file, however it grows.
 * @property isShared whether the lock is shared, so that others may hold shared locks on the range as well.
 * @since 2.0.0
 */
public class FileLock internal constructor(
    public val position: Long,
    public val size: Long,
    public val isShared: Boolean,
    private val key: FileKey?,
    private val handle: LockHandle,
    private val path: FilePath?,
) {
    private val once = OnceRelease()

    internal val range: LockRange get() = LockRange(position = position, size = size, isShared = isShared)

    /**
     * Whether the lock is still held: neither released nor dropped with its channel.
     *
     * @since 2.0.0
     */
    public val isValid: Boolean get() = !once.isReleased

    /**
     * Releases the lock; releasing it again does nothing.
     *
     * The call of the operating system does not block, so this function does not suspend.
     *
     * @return a success, or the failure of the operating system, after which the lock counts as released all the
     * same.
     * @since 2.0.0
     */
    public fun release(): FilesResult<Unit> {
        if (!once.claim()) return done.toResult(path)
        key?.let { known -> LockTable.free(known, range) }
        return handle.release().toResult(path)
    }

    internal fun dropped() {
        if (once.claim()) key?.let { known -> LockTable.free(known, range) }
    }

    override fun toString(): String = "FileLock(position=$position, size=$size, isShared=$isShared, isValid=$isValid)"
}
