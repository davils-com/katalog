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

import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val DEGRADED: String = "The file system is degraded by the faults of its recent operations"
private const val RECOVERED: String = "The file system is no longer degraded"
private const val EVENT_FAILED: String =
    "The event bus failed to take an event; later failures of the event bus are not logged"
private const val EVENTS_REJECTED: String = "The event bus rejected events"

internal class HealthLog(private val writer: LogWriter, private val notes: LogNotes?) {
    private val health: Logger = writer.child("health")

    fun degraded() {
        writer.write(health, LogLevel.Warn) { DEGRADED }
    }

    fun recovered() {
        writer.write(health, LogLevel.Info) { RECOVERED }
    }

    fun eventFailed(cause: Throwable) {
        writer.writeOnce(notes = notes, note = EVENT_BUS_NOTE, logger = health, level = LogLevel.Warn) {
            writer.failure(this, cause)
            EVENT_FAILED
        }
    }

    fun eventsRejected(count: Long) {
        if (!isDue(count)) return
        writer.write(health, LogLevel.Debug) {
            field(name = REJECTED_KEY, value = count)
            EVENTS_REJECTED
        }
    }
}
