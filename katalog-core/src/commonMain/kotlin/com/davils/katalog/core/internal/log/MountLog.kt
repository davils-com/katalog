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

package com.davils.katalog.core.internal.log

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.Scheme
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val CREATED: String = "A file system was created"
private const val CLOSED: String = "A file system was closed"
private const val ATTACHED: String = "A mount was attached"
private const val REFUSED: String = "A mount could not be attached"
private const val DETACHED: String = "A mount was detached"
private const val PROVIDER_CLOSE_FAILED: String = "A provider failed to close and its mount was detached without it"
private const val ARCHIVE_CLOSE_FAILED: String =
    "An archive failed to close; later failures of archives of this file system are not logged"
private const val LOCK_RELEASE_FAILED: String =
    "A lock of a provider failed to release; later failures of locks on this mount are not logged"

internal class MountLog(private val writer: LogWriter, private val notes: LogNotes?) {
    private val mounts: Logger = writer.child("mounts")

    fun created(count: Int) {
        writer.write(mounts, LogLevel.Info) {
            field(name = MOUNTS_KEY, value = count)
            CREATED
        }
    }

    fun closed() {
        writer.write(mounts, LogLevel.Info) { CLOSED }
    }

    fun attached(scheme: Scheme, isArchive: Boolean, isWatched: Boolean, isReadOnly: Boolean) {
        writer.writeAbout(scheme, mounts, LogLevel.Info) {
            scheme(scheme)
            field(name = ARCHIVE_KEY, value = isArchive)
            field(name = WATCHED_KEY, value = isWatched)
            field(name = READ_ONLY_KEY, value = isReadOnly)
            ATTACHED
        }
    }

    fun refused(scheme: Scheme, failure: FileFailure) {
        writer.writeAbout(scheme, mounts, LogLevel.Warn) {
            scheme(scheme)
            fileFailure(failure, writer)
            REFUSED
        }
    }

    fun detached(scheme: Scheme) {
        writer.writeAbout(scheme, mounts, LogLevel.Info) {
            scheme(scheme)
            DETACHED
        }
    }

    fun providerCloseFailed(scheme: Scheme, cause: Throwable) {
        writer.writeAbout(scheme, mounts, LogLevel.Warn) {
            scheme(scheme)
            writer.failure(this, cause)
            PROVIDER_CLOSE_FAILED
        }
    }

    fun archiveCloseFailed(cause: Throwable) {
        writer.writeOnce(notes = notes, note = ARCHIVE_CLOSE_NOTE, logger = mounts, level = LogLevel.Warn) {
            writer.failure(this, cause)
            ARCHIVE_CLOSE_FAILED
        }
    }

    fun lockReleaseFailed(scheme: Scheme, mountNotes: LogNotes?, cause: Throwable) {
        if (mountNotes == null || writer.isSilenced(scheme)) return
        writer.writeOnce(notes = mountNotes, note = LOCK_RELEASE_NOTE, logger = mounts, level = LogLevel.Warn) {
            scheme(scheme)
            writer.failure(this, cause)
            LOCK_RELEASE_FAILED
        }
    }
}
