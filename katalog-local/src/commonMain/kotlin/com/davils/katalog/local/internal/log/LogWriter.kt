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
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign

internal class LogWriter(settings: FileSystemLogging) {
    private val failures: AtomicLong = AtomicLong(0L)

    val isActive: Boolean = settings.logger !== Logger.None

    val logger: Logger = childOf(settings.logger)

    val failureCount: Long get() = failures.load()

    fun failed() {
        failures += 1
    }

    fun onceOrNull(): AtomicBoolean? = AtomicBoolean(false).takeIf { isActive }

    inline fun write(level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        if (!isActive || !enterLogging()) return
        try {
            val written = isolated { logger.log(level, event) }
            if (written.isFailure) failed()
        } finally {
            leaveLogging()
        }
    }

    inline fun writeOnce(once: AtomicBoolean?, level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        val pending = once ?: return
        if (!enterLogging()) return
        try {
            val written = isolated {
                val isWanted = logger.isEnabled(level) && pending.compareAndSet(expectedValue = false, newValue = true)
                if (isWanted) logger.log(level, event)
            }
            if (written.isFailure) failed()
        } finally {
            leaveLogging()
        }
    }

    private fun childOf(root: Logger): Logger {
        if (!isActive) return Logger.None
        val made = isolated { root.child(LOCAL) }
        return made.getOrElse {
            failed()
            Logger.None
        }
    }

    private companion object {
        const val LOCAL: String = "local"
    }
}
