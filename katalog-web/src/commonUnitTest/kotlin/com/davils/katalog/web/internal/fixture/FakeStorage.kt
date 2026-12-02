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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.web.internal.BrowserFailure
import com.davils.katalog.web.internal.StorageBackend
import com.davils.katalog.web.internal.StorageNotice
import com.davils.katalog.web.internal.StorageRead

internal class FakeStorage(vararg seeded: Pair<String, String>) : StorageBackend {
    val entries: MutableMap<String, String> = linkedMapOf(pairs = seeded)
    val notices: MutableList<StorageNotice> = mutableListOf()
    var reportedLength: Int? = null
    var readFailure: BrowserFailure? = null
    var writeFailure: BrowserFailure? = null
    var removeFailure: BrowserFailure? = null
    var subscriptions: Int = 0
    var closings: Int = 0

    override fun isAvailable(): Boolean = true

    override fun length(): Int = reportedLength ?: entries.size

    override fun keyAt(index: Int, maxLength: Int): String? {
        val key = entries.keys.elementAtOrNull(index)
        return key?.takeIf { found -> found.length <= maxLength }
    }

    override fun read(key: String, maxLength: Int): StorageRead {
        val failure = readFailure
        if (failure != null) return StorageRead.Failed(failure)
        return entries[key]?.let { value -> readOf(value, maxLength) } ?: StorageRead.Absent
    }

    override fun write(key: String, value: String): BrowserFailure? {
        val failure = writeFailure
        if (failure == null) entries[key] = value
        return failure
    }

    override fun remove(key: String): BrowserFailure? {
        val failure = removeFailure
        if (failure == null) entries.remove(key)
        return failure
    }

    override fun subscribe(maxKeyLength: Int, listener: (StorageNotice) -> Unit): AutoCloseable {
        subscriptions += 1
        notices.forEach(listener)
        return AutoCloseable { closings += 1 }
    }

    private fun readOf(value: String, maxLength: Int): StorageRead = when (value.length > maxLength) {
        true -> StorageRead.TooLong
        false -> StorageRead.Found(value)
    }
}
