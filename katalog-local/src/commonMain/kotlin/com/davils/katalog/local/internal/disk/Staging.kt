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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.files.DiskDirectory
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.identity.UuidV7
import com.davils.kore.core.identity.generator.UuidGenerator
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

internal class Staging(
    private val uuids: UuidGenerator<UuidV7>,
    private val clock: Clock,
    private val grace: Duration,
) {
    fun next(): String {
        val token = uuids.next().toString()
        return ReservedNames.staging(token.filter { character -> character != '-' })
    }

    suspend fun swept(directory: DiskDirectory, names: List<String>): Int {
        val expiry = clock.now() - grace
        val stale = names.filter(ReservedNames::isStaging)
        return stale.count { name -> attempted { isSwept(directory, name, expiry) }.getOrDefault(false) }
    }

    private suspend fun isSwept(directory: DiskDirectory, name: String, expiry: Instant): Boolean {
        val entry = directory.entry(name)
        val info = entry.info()
        val isStale = info.isFile && info.lastModified < expiry
        return isStale && entry.deleteIfExists()
    }
}
