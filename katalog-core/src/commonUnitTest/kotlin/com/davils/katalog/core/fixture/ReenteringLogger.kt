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

package com.davils.katalog.core.fixture

import com.davils.katalog.core.access.AccessRefusal
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.internal.log.FileSystemLog
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.LoggerName
import com.davils.kore.kheck.record.LogEvent

internal class ReenteringLogger(private val log: () -> FileSystemLog?) : Logger {
    val recorded: MutableList<String> = mutableListOf()

    var reenter: (FileSystemLog) -> Unit = { inner ->
        inner.access.denied(
            scheme = MEMORY,
            operation = FileOperation.Read,
            refusal = AccessRefusal.ReservedName,
            principal = null,
        )
    }

    override val name: LoggerName = LoggerName(ROOT_LOGGER)

    override fun isEnabled(level: LogLevel): Boolean = true

    override fun emit(level: LogLevel, event: LogEvent) {
        recorded += event.message
        val reentered = log() ?: return
        reenter(reentered)
    }

    override fun child(name: String): Logger = this
}
