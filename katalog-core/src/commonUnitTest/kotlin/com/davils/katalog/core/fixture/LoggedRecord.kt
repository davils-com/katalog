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

import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.record.LogEvent
import com.davils.kore.kheck.record.LogValue
import kotlin.time.Duration

class LoggedRecord(val level: LogLevel, val logger: String, val event: LogEvent) {
    val message: String get() = event.message

    val fields: Map<String, LogValue> get() = event.fields

    val cause: Throwable? get() = event.cause

    fun text(key: String): String? {
        val value = fields[key] as? LogValue.Text
        return value?.value
    }

    fun number(key: String): Long? {
        val value = fields[key] as? LogValue.Integer
        return value?.value
    }

    fun flag(key: String): Boolean? {
        val value = fields[key] as? LogValue.Bool
        return value?.isTrue
    }

    fun elapsed(key: String): Duration? {
        val value = fields[key] as? LogValue.Elapsed
        return value?.duration
    }

    override fun toString(): String = "$level $logger: $message $fields"
}
