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

import com.davils.katalog.files.internal.disk.Lease
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.toResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

private const val POLL_MILLIS: Long = 100

/**
 * A watch of a directory, the counterpart of a `java.nio.file.WatchService` with one registration, started by
 * [LocalFiles.watch].
 *
 * Changes are queued by the operating system and the watch, at most [LocalFilesConfiguration.watchCapacity] of them;
 * when the queue overflows, [WatchEvent.Overflow] says that changes were lost and the directory must be read again.
 * A watch observes names, not files: a file renamed in the directory is reported as one name deleted and another
 * created. [FilesCapabilities.isNativeWatch] tells whether the operating system feeds the watch or the backend polls.
 *
 * The watch must be closed by its user; closing it ends [events] and makes [next] fail with [FileError.Closed], and
 * closing it twice does nothing. It is safe to share between coroutines and threads, but every change is delivered
 * once, to whoever asks first.
 *
 * @property path the directory being watched.
 * @property isRecursive whether the directories below [path] are watched as well.
 * @since 2.0.0
 */
public class FileWatch internal constructor(
    public val path: FilePath,
    public val isRecursive: Boolean,
    private val files: LocalFiles,
    handle: WatchHandle,
) : AutoCloseable {
    private val lease = Lease(handle) { opened -> opened.close() }

    /**
     * Whether the watch is still open.
     *
     * @since 2.0.0
     */
    public val isOpen: Boolean get() = lease.isOpen

    /**
     * Waits for the next changes and returns them; the wait is cancellable within a tenth of a second.
     *
     * @return the changes, never empty, or the failure that ended the watch.
     * @since 2.0.0
     */
    public suspend fun next(): FilesResult<List<WatchEvent>> {
        while (true) {
            val polled = withContext(
                files.configuration.context,
            ) { lease.leased { handle -> handle.next(POLL_MILLIS) } }
            val result = polled.toResult(path)
            val isEmpty = result is FilesResult.Success && result.value.isEmpty()
            if (!isEmpty) return result
            yield()
        }
    }

    /**
     * Returns the changes as a cold flow that collects [next] until the watch fails or is closed, and then completes;
     * the failure is not thrown, so a collector that must know it calls [next] itself.
     *
     * @return the flow of changes.
     * @since 2.0.0
     */
    public fun events(): Flow<WatchEvent> = flow {
        var batch = next()
        while (batch is FilesResult.Success) {
            batch.value.forEach { event -> emit(event) }
            batch = next()
        }
    }

    /**
     * Ends the watch; ending it again does nothing.
     *
     * @since 2.0.0
     */
    override fun close() {
        lease.close()
    }

    override fun toString(): String = "FileWatch(isRecursive=$isRecursive, isOpen=$isOpen)"
}
