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

import com.davils.katalog.files.internal.disk.Locking
import kotlin.time.Duration

/**
 * Runs [block] while holding a lock on the whole file, waiting at most [timeout] for another holder:
 * `withLock { }` for an exclusive lock, `withLock(shared = true, timeout = 5.seconds) { }` for readers.
 *
 * The file is created when it is missing, without following a symbolic link. The lock is taken on the opened file,
 * which is its identity, not on its path. It is advisory on POSIX: it keeps out other `withLock` and `update` calls on
 * that file and every program that locks it, of any process, but not a program that ignores locks. A `write` or an
 * `update` replaces the file atomically with a new file renamed over the path, so once the path is replaced, by such
 * a call inside [block] or by a writer that takes no lock, the lock no longer covers the path and other `withLock` and
 * `update` calls lock the new file at once. To guard a path that is replaced, lock a separate lock file next to it.
 * Every wait is bounded; the lock is released when [block] returns, throws or is cancelled.
 *
 * @param T the type of the result.
 * @param shared whether the lock may be shared with other shared locks, for readers.
 * @param timeout how long to wait for another holder at most; [LockPolicy.timeout] of the disk by default.
 * @param block runs under the lock.
 * @return what [block] returns.
 * @throws IllegalArgumentException if [timeout] is not positive.
 * @throws FileException if another holder kept the lock for [timeout], with [FileError.Timeout] and
 * [FileOperation.Lock], or the file cannot be opened, with [FileOperation.Open]; [block] throws what it throws.
 * @since 2.0.0
 */
public suspend fun <T> DiskFile.withLock(
    shared: Boolean = false,
    timeout: Duration = disk.configuration.locks.timeout,
    block: suspend () -> T,
): T {
    val handle = spot.run(FileOperation.Open) { Locking.opened(spot, shared) }
    return FileChannel(spot = spot, handle = handle, isAppending = false).use { channel ->
        channel.lock(shared = shared, timeout = timeout).use { block() }
    }
}

/**
 * Runs [block] while holding a lock on the whole file if no other holder keeps one, without waiting:
 * `tryWithLock { } ?: println("busy")`.
 *
 * The file is created when it is missing, and the lock covers the opened file, not its path, as [withLock] describes:
 * once the path is replaced, the lock no longer covers it.
 *
 * @param T the type of the result.
 * @param shared whether the lock may be shared with other shared locks, for readers.
 * @param block runs under the lock.
 * @return what [block] returns, or `null` when another holder keeps a lock.
 * @throws FileException if the file cannot be opened, with [FileOperation.Open], or the lock fails, with
 * [FileOperation.Lock]; [block] throws what it throws.
 * @since 2.0.0
 */
public suspend fun <T> DiskFile.tryWithLock(shared: Boolean = false, block: suspend () -> T): T? {
    val handle = spot.run(FileOperation.Open) { Locking.opened(spot, shared) }
    return FileChannel(spot = spot, handle = handle, isAppending = false).use { channel ->
        channel.tryLock(shared = shared)?.use { block() }
    }
}
