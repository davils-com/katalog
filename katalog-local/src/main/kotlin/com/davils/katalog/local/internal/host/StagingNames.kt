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

package com.davils.katalog.local.internal.host

import com.davils.katalog.core.provider.ReservedNames
import com.davils.kore.core.identity.UuidV7
import com.davils.kore.core.identity.generator.UuidGenerator

internal class StagingNames(private val uuids: UuidGenerator<UuidV7>) {
    fun next(): String {
        val token = uuids.next().toString()
        return ReservedNames.staging(token.filter { character -> character != '-' })
    }

    companion object {
        const val PREFIX: String = ".katalog-staging."

        fun isStaging(name: String): Boolean = ReservedNames.isStaging(name)
    }
}
