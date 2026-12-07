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

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.core.log.FileSystemLoggingBuilder
import com.davils.katalog.core.log.fileSystemLogging
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.LoggerName
import com.davils.kore.kheck.record.LogEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

const val ROOT_LOGGER: String = "katalog"

class RecordingLogger private constructor(
    override val name: LoggerName,
    private val threshold: LogLevel,
    private val journal: MutableStateFlow<List<LoggedRecord>>,
    private val children: MutableStateFlow<List<String>>,
) : Logger {
    val records: List<LoggedRecord> get() = journal.value

    val messages: List<String> get() = records.map { record -> record.message }

    val made: List<String> get() = children.value

    constructor(threshold: LogLevel = LogLevel.Trace) : this(
        name = LoggerName(ROOT_LOGGER),
        threshold = threshold,
        journal = MutableStateFlow(emptyList()),
        children = MutableStateFlow(emptyList()),
    )

    override fun isEnabled(level: LogLevel): Boolean = level.isAtLeast(threshold)

    override fun emit(level: LogLevel, event: LogEvent) {
        journal.update { recorded -> recorded + LoggedRecord(level, name.value, event) }
    }

    override fun child(name: String): Logger {
        val child = this.name.child(name)
        children.update { names -> names + child.value }
        return RecordingLogger(name = child, threshold = threshold, journal = journal, children = children)
    }

    fun single(message: String): LoggedRecord = records.single { record -> record.message == message }

    fun of(message: String): List<LoggedRecord> = records.filter { record -> record.message == message }
}

fun loggingTo(logger: Logger, configure: FileSystemLoggingBuilder.() -> Unit = {}): FileSystemLogging =
    fileSystemLogging {
        this.logger = logger
        configure()
    }
