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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.ensureExists
import com.davils.katalog.local.Durability
import com.davils.katalog.local.internal.disk.Location
import com.davils.katalog.local.internal.disk.ProviderConversions
import com.davils.katalog.local.internal.disk.Refused
import com.davils.katalog.local.internal.disk.Resolver

internal class LocalDirectories(private val isOwnerOnly: Boolean, private val durability: Durability) {
    suspend fun created(resolver: Resolver, names: List<String>) {
        for (depth in 1..names.size) ensured(resolver.leafOf(names.take(depth)))
    }

    suspend fun synced(directory: DiskDirectory) {
        if (durability == Durability.Durable) directory.sync()
    }

    private suspend fun ensured(location: Location) {
        val info = location.infoOrNull() ?: made(location)
        val kind = ProviderConversions.kindOf(info)
        if (kind != FileKind.Directory) {
            throw Refused(
                FileFailure.WrongKind(expected = FileKind.Directory, actual = kind),
            )
        }
    }

    private suspend fun made(location: Location): FileInfo {
        location.directory().ensureExists { if (isOwnerOnly) ownerOnly() }
        synced(location.parent())
        return location.info()
    }
}
