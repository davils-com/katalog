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

package com.davils.katalog.local.internal.log

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private val inside: ThreadLocal<BooleanArray> = ThreadLocal.withInitial { BooleanArray(1) }

internal class LogWriter(settings: FileSystemLogging) {
    private val failures: AtomicLong = AtomicLong(0L)

    val isActive: Boolean = settings.logger !== Logger.None

    val logger: Logger = childOf(settings.logger)

    val failureCount: Long get() = failures.get()

    fun failed() {
        failures.incrementAndGet()
    }

    fun onceOrNull(): AtomicBoolean? = AtomicBoolean(false).takeIf { isActive }

    inline fun write(level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        if (!isActive || !entered()) return
        try {
            val written = isolated { logger.log(level, event) }
            if (written.isFailure) failed()
        } finally {
            left()
        }
    }

    inline fun writeOnce(once: AtomicBoolean?, level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        val pending = once ?: return
        if (!entered()) return
        try {
            val written = isolated {
                val isWanted = logger.isEnabled(level) && pending.compareAndSet(false, true)
                if (isWanted) logger.log(level, event)
            }
            if (written.isFailure) failed()
        } finally {
            left()
        }
    }

    fun entered(): Boolean {
        val flag = inside.get()
        val isFree = !flag[0]
        flag[0] = true
        return isFree
    }

    fun left() {
        inside.get()[0] = false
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
