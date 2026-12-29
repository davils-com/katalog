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
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.WatchEvent
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class RootedWatch private constructor(
    private val watch: WatchHandle,
    private val backend: FileBackend,
    private val root: FilePath,
    private val key: FileKey?,
    private val grace: Duration,
) : WatchHandle {
    private val lock = guard()
    private var lost: TimeMark? = null

    override fun next(timeoutMillis: Long): Raw<List<WatchEvent>> {
        val since = lock.locked { lost }
        val isExpired = since != null && since.elapsedNow() >= grace
        if (isExpired) return FileError.NotFound.failed()
        val read = watch.next(timeoutMillis)
        if (since == null) checkRoot()
        val isDrained = since != null && read.valueOrNull()?.isEmpty() == true
        return FileError.NotFound.failed().takeIf { isDrained } ?: read
    }

    override fun close() {
        watch.close()
    }

    private fun checkRoot() {
        val current = keyOf(backend, root)
        val isReplaced = current is Raw.Ok && current.value != key
        val isLost = isReplaced || current.isVanished
        if (isLost) lock.locked { lost = TimeSource.Monotonic.markNow() }
    }

    companion object {
        val DRAIN_GRACE: Duration = 1.seconds

        fun opened(
            backend: FileBackend,
            root: FilePath,
            grace: Duration = DRAIN_GRACE,
            open: () -> Raw<WatchHandle>,
        ): Raw<WatchHandle> = keyOf(backend, root).then { key ->
            open().map { watch ->
                RootedWatch(watch = watch, backend = backend, root = root, key = key, grace = grace)
            }
        }

        private fun keyOf(backend: FileBackend, root: FilePath): Raw<FileKey?> {
            val opened = backend.searchDirectory(root)
            return opened.then { directory ->
                directory.using { handle -> handle.attributes().map { attributes -> attributes.key } }
            }
        }
    }
}
