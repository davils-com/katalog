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

import com.davils.katalog.core.path.Scheme
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import kotlin.time.Duration

private const val WATCHING: String = "A watcher is watching its mount"
private const val FAILED: String = "A watcher failed and is restarted"
private const val RECOVERED: String = "A watcher recovered"
private const val GAVE_UP: String = "A watcher gave up and its mount is no longer watched"
private const val STOPPED: String = "A watcher was stopped"
private const val LOST_TRACK: String = "A watcher lost track of changes and its mount is resynchronized"
private const val DROPPED: String =
    "A watcher named a path beyond the limits of the file system, which was not refreshed"

internal class WatcherLog(private val writer: LogWriter) {
    private val watchers: Logger = writer.child("watchers")

    fun watching(scheme: Scheme) {
        writer.writeAbout(scheme, watchers, LogLevel.Info) {
            scheme(scheme)
            WATCHING
        }
    }

    fun failed(scheme: Scheme, attempt: Int, cause: String, delay: Duration) {
        writer.writeAbout(scheme, watchers, LogLevel.Warn) {
            scheme(scheme)
            field(name = ATTEMPT_KEY, value = attempt)
            field(name = CAUSE_KEY, value = writer.bounded(cause))
            duration(name = DELAY_KEY, value = delay)
            FAILED
        }
    }

    fun recovered(scheme: Scheme) {
        writer.writeAbout(scheme, watchers, LogLevel.Info) {
            scheme(scheme)
            RECOVERED
        }
    }

    fun gaveUp(scheme: Scheme, cause: String) {
        writer.writeAbout(scheme, watchers, LogLevel.Error) {
            scheme(scheme)
            field(name = CAUSE_KEY, value = writer.bounded(cause))
            GAVE_UP
        }
    }

    fun lostTrack(scheme: Scheme, cause: TrackLoss, notes: LogNotes?) {
        val count = notes?.nextLoss() ?: return
        if (!isDue(count)) return
        writer.writeAbout(scheme, watchers, LogLevel.Warn) {
            scheme(scheme)
            field(name = CAUSE_KEY, value = cause.name)
            field(name = OCCURRENCES_KEY, value = count)
            LOST_TRACK
        }
    }

    fun stopped(scheme: Scheme) {
        writer.writeAbout(scheme, watchers, LogLevel.Info) {
            scheme(scheme)
            STOPPED
        }
    }

    fun dropped(scheme: Scheme) {
        writer.writeAbout(scheme, watchers, LogLevel.Debug) {
            scheme(scheme)
            DROPPED
        }
    }
}
