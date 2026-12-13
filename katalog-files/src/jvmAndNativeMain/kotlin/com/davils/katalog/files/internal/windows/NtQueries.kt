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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull

internal object NtQueries {
    fun stat(api: NtApi, handle: Long): Raw<NtStat> {
        val bytes = ByteArray(NtConstants.STAT_SIZE)
        return NtErrors.decoded(api.stat(handle, bytes)).map { NtRecords.stat(bytes) }
    }

    fun attributes(api: NtApi, handle: Long): Raw<FileAttributes> =
        stat(api, handle).map { found -> found.attributesWith(keyOf(api, handle)) }

    fun ownedAttributes(api: NtApi, handle: Long): Raw<FileAttributes> = stat(api, handle).map { found ->
        val owner = text(NtConstants.SID_CHARACTERS) { target -> api.ownerSid(handle, target) }
        found.attributesWith(key = keyOf(api, handle), owner = owner.valueOrNull())
    }

    fun text(characters: Int, read: (ByteArray) -> Long): Raw<String> {
        val bytes = ByteArray(characters * Char.SIZE_BYTES)
        return NtErrors.decoded(read(bytes)).then { count ->
            NtRecords.text(bytes, count)?.let { text -> Raw.Ok(text) } ?: FileError.Failed.failed()
        }
    }

    private fun keyOf(api: NtApi, handle: Long): String? {
        val bytes = ByteArray(NtConstants.IDENTITY_SIZE)
        val isIdentified = api.identify(handle, bytes) >= 0
        return NtRecords.identity(bytes).takeIf { isIdentified }
    }
}
