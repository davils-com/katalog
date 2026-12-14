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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.katalog.local.internal.log

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.files.FileError
import com.davils.katalog.local.internal.provider.WatcherKind
import com.davils.knot.platform.HostSystem
import com.davils.kore.kheck.LogLevel
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val FALLBACK: String =
    "The native watcher is not available and the disk is polled instead; later watchers of this provider are " +
        "not logged about it"
private const val OPENED: String = "A watcher of the disk was opened"
private const val REFUSED: String = "A watcher of the disk could not be opened"
private const val STOPPED: String =
    "A watcher of the disk failed; its hints end with the failure, so that the file system restarts the watch"
private const val ENDED: String =
    "A watcher of the disk ended; its hints end too, so that the file system restarts the watch"
private const val LOCK_RELEASE_FAILED: String =
    "A lock of the disk could not be released; later failures of locks of this provider are not logged"
private const val CLOSED: String = "A provider of the local disk was closed"
private const val UNCONFINED: String =
    "The disk does not confine access below the root, so every operation of this provider is refused; later " +
        "refusals are not logged"

internal class LocalLog(settings: FileSystemLogging) {
    private val writer: LogWriter = LogWriter(settings)
    private val lockRelease: AtomicBoolean? = writer.onceOrNull()
    private val fallback: AtomicBoolean? = writer.onceOrNull()
    private val unconfined: AtomicBoolean? = writer.onceOrNull()

    val failureCount: Long get() = writer.failureCount

    fun watcherFallback(system: HostSystem) {
        writer.writeOnce(fallback, LogLevel.Warn) {
            field(name = SYSTEM_KEY, value = system.name)
            field(name = WATCHER_KIND_KEY, value = WatcherKind.Polling.name)
            FALLBACK
        }
    }

    fun watcherOpened(kind: WatcherKind) {
        writer.write(LogLevel.Debug) {
            field(name = WATCHER_KIND_KEY, value = kind.name)
            OPENED
        }
    }

    fun watcherRefused(kind: WatcherKind, failure: FileError) {
        writer.write(LogLevel.Warn) {
            field(name = WATCHER_KIND_KEY, value = kind.name)
            field(name = HOST_FAILURE_KEY, value = failure.name)
            REFUSED
        }
    }

    fun watcherStopped(kind: WatcherKind, failure: FileError) {
        writer.write(LogLevel.Warn) {
            field(name = WATCHER_KIND_KEY, value = kind.name)
            field(name = HOST_FAILURE_KEY, value = failure.name)
            STOPPED
        }
    }

    fun watcherEnded(kind: WatcherKind) {
        writer.write(LogLevel.Warn) {
            field(name = WATCHER_KIND_KEY, value = kind.name)
            ENDED
        }
    }

    fun lockReleaseFailed(failure: FileError) {
        writer.writeOnce(lockRelease, LogLevel.Warn) {
            field(name = HOST_FAILURE_KEY, value = failure.name)
            LOCK_RELEASE_FAILED
        }
    }

    fun unconfinedDisk(system: HostSystem) {
        writer.writeOnce(unconfined, LogLevel.Warn) {
            field(name = SYSTEM_KEY, value = system.name)
            UNCONFINED
        }
    }

    fun closed() {
        writer.write(LogLevel.Debug) { CLOSED }
    }
}
