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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebLimits
import com.davils.katalog.web.WebStorageConfiguration
import com.davils.katalog.web.WebStorageFailure
import com.davils.katalog.web.WebStorageResult
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

private const val EXISTENCE_PROBE_LENGTH: Int = 0

internal class PrefixedStorage(
    private val configuration: WebStorageConfiguration,
    private val backend: StorageBackend,
) {
    private val prefix: String = configuration.prefix

    fun isAvailable(): Boolean = backend.isAvailable()

    fun get(key: String): WebStorageResult<String?> {
        if (!StorageKeys.isValidKey(key)) return WebStorageResult.Failure(WebStorageFailure.InvalidKey)
        return resultOf(backend.read(key = prefix + key, maxLength = configuration.maxValueLength))
    }

    fun set(key: String, value: String): WebStorageResult<Unit> {
        val refusal = refusalOfWrite(key = key, value = value)
        val failure = refusal ?: backend.write(key = prefix + key, value = value)?.let(::storageFailureOf)
        return failure?.let { found -> WebStorageResult.Failure(found) } ?: WebStorageResult.Success(Unit)
    }

    fun remove(key: String): WebStorageResult<Boolean> {
        if (!StorageKeys.isValidKey(key)) return WebStorageResult.Failure(WebStorageFailure.InvalidKey)
        val fullKey = prefix + key
        val existing = backend.read(key = fullKey, maxLength = EXISTENCE_PROBE_LENGTH)
        val failure = (existing as? StorageRead.Failed)?.failure ?: backend.remove(fullKey)
        val hasExisted = existing !is StorageRead.Absent
        return failure?.let { found -> WebStorageResult.Failure(storageFailureOf(found)) }
            ?: WebStorageResult.Success(hasExisted)
    }

    fun keys(): WebStorageResult<List<String>> = scan()

    fun count(): WebStorageResult<Int> = when (val own = scan()) {
        is WebStorageResult.Failure -> own
        is WebStorageResult.Success -> WebStorageResult.Success(own.value.size)
    }

    fun clear(): WebStorageResult<Int> = when (val own = scan()) {
        is WebStorageResult.Failure -> own
        is WebStorageResult.Success -> removeAll(own.value)
    }

    private fun removeAll(keys: List<String>): WebStorageResult<Int> {
        val failure = keys.firstNotNullOfOrNull { key -> backend.remove(prefix + key) }
        return failure?.let { found -> WebStorageResult.Failure(storageFailureOf(found)) }
            ?: WebStorageResult.Success(keys.size)
    }

    private fun refusalOfWrite(key: String, value: String): WebStorageFailure? {
        val shapeRefusal = WebStorageFailure.InvalidKey.takeUnless { StorageKeys.isValidKey(key) }
            ?: WebStorageFailure.ValueTooLong.takeIf { value.length > configuration.maxValueLength }
        return shapeRefusal ?: refusalOfNewKey(prefix + key)
    }

    private fun refusalOfNewKey(fullKey: String): WebStorageFailure? {
        val existing = backend.read(key = fullKey, maxLength = EXISTENCE_PROBE_LENGTH)
        if (existing !is StorageRead.Absent) return (existing as? StorageRead.Failed)?.let(::failureOfRead)
        val own = scan()
        val isFull = own.valueOrNull().orEmpty().size >= configuration.maxKeys
        return own.failureOrNull() ?: WebStorageFailure.TooManyKeys.takeIf { isFull }
    }

    private fun scan(): WebStorageResult<List<String>> {
        val length = backend.length()
        val refusal = WebStorageFailure.Unavailable.takeIf { length < 0 }
            ?: WebStorageFailure.TooManyEntries.takeIf { length > WebLimits.MAX_SCANNED_ENTRIES }
        if (refusal != null) return WebStorageResult.Failure(refusal)
        val own = (0..<length).mapNotNull { index -> ownKeyAt(index) }
        val sorted = own.distinct().sorted()
        return WebStorageResult.Success(sorted.immutableList())
    }

    private fun ownKeyAt(index: Int): String? {
        val fullKey = backend.keyAt(index = index, maxLength = StorageKeys.MAX_FULL_KEY_LENGTH)
        return fullKey?.let { found -> StorageKeys.ownKeyOf(found, prefix) }
    }

    private fun failureOfRead(read: StorageRead.Failed): WebStorageFailure = storageFailureOf(read.failure)

    private fun resultOf(read: StorageRead): WebStorageResult<String?> = when (read) {
        is StorageRead.Found -> WebStorageResult.Success(read.value)
        StorageRead.Absent -> WebStorageResult.Success(null)
        StorageRead.TooLong -> WebStorageResult.Failure(WebStorageFailure.ValueTooLong)
        is StorageRead.Failed -> WebStorageResult.Failure(storageFailureOf(read.failure))
    }
}
