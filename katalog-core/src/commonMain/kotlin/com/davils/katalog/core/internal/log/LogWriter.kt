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

package com.davils.katalog.core.internal.log

import com.davils.katalog.core.log.FailureLogging
import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.path.Scheme
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

private const val UNNAMED: String = "Throwable"

internal class LogWriter(val settings: FileSystemLogging) {
    private val failures: AtomicLong = AtomicLong(0L)

    val isActive: Boolean = settings.logger !== Logger.None

    val failureCount: Long get() = failures.load()

    fun child(name: String): Logger {
        if (!isActive) return Logger.None
        val made = isolated { settings.logger.child(name) }
        return made.getOrElse {
            failed()
            Logger.None
        }
    }

    fun notesOrNull(): LogNotes? = LogNotes().takeIf { isActive }

    fun failed() {
        failures.incrementAndFetch()
    }

    fun isSilenced(scheme: Scheme): Boolean {
        val silenced = settings.silenced
        return silenced.isNotEmpty() && scheme in silenced
    }

    inline fun write(logger: Logger, level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        if (!isActive || !enterLogging()) return
        try {
            val written = isolated { logger.log(level, event) }
            if (written.isFailure) failed()
        } finally {
            leaveLogging()
        }
    }

    inline fun writeAbout(
        scheme: Scheme,
        logger: Logger,
        level: LogLevel,
        crossinline event: LogEventBuilder.() -> String,
    ) {
        if (!isActive || !enterLogging()) return
        try {
            val written = isolated {
                val isWanted = logger.isEnabled(level) && !isSilenced(scheme)
                if (isWanted) logger.log(level, event)
            }
            if (written.isFailure) failed()
        } finally {
            leaveLogging()
        }
    }

    inline fun writeOnce(
        notes: LogNotes?,
        note: Int,
        logger: Logger,
        level: LogLevel,
        crossinline event: LogEventBuilder.() -> String,
    ) {
        val pending = notes ?: return
        if (!enterLogging()) return
        try {
            val written = isolated {
                val isWanted = logger.isEnabled(level) && pending.claim(note)
                if (isWanted) logger.log(level, event)
            }
            if (written.isFailure) failed()
        } finally {
            leaveLogging()
        }
    }

    fun failure(event: LogEventBuilder, cause: Throwable) {
        event.field(name = FAILURE_TYPE_KEY, value = bounded(cause::class.simpleName ?: UNNAMED))
        if (settings.failures == FailureLogging.Full) event.cause(cause)
    }

    fun bounded(text: String): String = text.take(FileSystemLogging.MAXIMUM_TEXT_LENGTH)
}
