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

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.internal.telemetry.Outcome
import com.davils.katalog.core.limit.FileLimit
import com.davils.katalog.core.path.Scheme
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val DENIED: String = "An operation was denied"
private const val EXCEEDED: String = "An operation broke a limit"
private const val BREACHED: String = "An operation tried to leave its mount"
private const val NAMES_REFUSED: String = "A listing held names that were refused"
private const val ENTRIES_SKIPPED: String = "An archive was opened with entries left out because their names are unsafe"

internal class AccessLog(private val writer: LogWriter) {
    private val access: Logger = writer.child("access")

    fun denied(scheme: Scheme, operation: FileOperation, refusal: AccessRefusal, principal: String?) {
        writer.writeAbout(scheme, access, LogLevel.Debug) {
            scheme(scheme)
            field(name = OPERATION_KEY, value = operation.name)
            field(name = REFUSAL_KEY, value = Outcome.label(refusal::class.simpleName.orEmpty()))
            val shown = principal?.takeIf { writer.settings.arePrincipalsLogged }
            shown?.let { id -> field(name = PRINCIPAL_KEY, value = writer.bounded(id)) }
            DENIED
        }
    }

    fun exceeded(scheme: Scheme, limit: FileLimit, actual: Long, allowed: Long) {
        writer.writeAbout(scheme, access, LogLevel.Debug) {
            scheme(scheme)
            field(name = LIMIT_KEY, value = limit.name)
            field(name = ACTUAL_KEY, value = actual)
            field(name = ALLOWED_KEY, value = allowed)
            EXCEEDED
        }
    }

    fun breached(scheme: Scheme, operation: FileOperation, notes: LogNotes?) {
        val count = notes?.nextBreach() ?: return
        if (!isDue(count)) return
        writer.writeAbout(scheme, access, LogLevel.Warn) {
            scheme(scheme)
            field(name = OPERATION_KEY, value = operation.name)
            field(name = OCCURRENCES_KEY, value = count)
            BREACHED
        }
    }

    fun namesRefused(scheme: Scheme, count: Int) {
        writer.writeAbout(scheme, access, LogLevel.Debug) {
            scheme(scheme)
            field(name = NAMES_KEY, value = count)
            NAMES_REFUSED
        }
    }

    fun entriesSkipped(scheme: Scheme, count: Int) {
        writer.writeAbout(scheme, access, LogLevel.Debug) {
            scheme(scheme)
            field(name = SKIPPED_KEY, value = count)
            ENTRIES_SKIPPED
        }
    }
}
