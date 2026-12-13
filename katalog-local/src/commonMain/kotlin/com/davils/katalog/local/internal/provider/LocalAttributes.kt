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

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.provider.DirectoryEntry
import com.davils.katalog.files.FileInfo
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.disk.Location
import com.davils.katalog.local.internal.disk.ProviderConversions
import com.davils.katalog.local.internal.disk.Refused

internal object LocalAttributes {
    suspend fun of(location: Location): FileAttributes = attributesOf(location, location.info())

    suspend fun entryOf(location: Location, name: String): DirectoryEntry? =
        location.infoOrNull()?.let { info -> DirectoryEntry(name, attributesOf(location, info)) }

    suspend fun checked(location: Location, expected: FileKind): FileInfo {
        val info = location.info()
        val actual = ProviderConversions.kindOf(info)
        if (actual != expected) throw Refused(FileFailure.WrongKind(expected = expected, actual = actual))
        return info
    }

    suspend fun linkTarget(location: Location): String {
        val target = location.target()
        return target.toString()
    }

    private suspend fun attributesOf(location: Location, info: FileInfo): FileAttributes {
        val target = location.takeIf { info.isLink }?.let { link -> linkTarget(link) }
        val shown = target?.takeIf { text -> text.length <= LocalLimits.MAX_LINK_TARGET_LENGTH }
        return ProviderConversions.attributesOf(info = info, name = location.name, linkTarget = shown)
    }
}
