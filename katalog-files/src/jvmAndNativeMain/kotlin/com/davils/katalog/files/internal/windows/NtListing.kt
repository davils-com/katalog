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

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull

private const val SELF: String = "."
private const val PARENT: String = ".."
private const val SPECIAL_NAMES: Int = 2

internal object NtListing {
    fun names(api: NtApi, handle: Long, limit: Int): Raw<List<String>> {
        val page = ByteArray(NtConstants.DIRECTORY_PAGE_SIZE)
        val found = ArrayList<String>()
        var outcome: Raw<Boolean> = Raw.Ok(true)
        var isRestarting = true
        while (outcome.valueOrNull() == true && found.size - SPECIAL_NAMES <= limit) {
            outcome = paged(api = api, handle = handle, page = page, isRestarting = isRestarting, found = found)
            isRestarting = false
        }
        return outcome.then { isMore -> finished(found, limit, isMore) }
    }

    private fun paged(
        api: NtApi,
        handle: Long,
        page: ByteArray,
        isRestarting: Boolean,
        found: MutableList<String>,
    ): Raw<Boolean> {
        val result = api.readDirectory(handle, page, isRestarting)
        val isEnd = NtErrors.codeOf(result) == NtErrors.ERROR_NO_MORE_FILES
        if (isEnd) return Raw.Ok(false)
        return NtErrors.decoded(result).then { length -> added(NtRecords.names(page, length), found) }
    }

    private fun added(names: List<String>?, found: MutableList<String>): Raw<Boolean> {
        if (names == null) return FileError.Failed.failed()
        found.addAll(names)
        return Raw.Ok(true)
    }

    private fun finished(found: List<String>, limit: Int, isMore: Boolean): Raw<List<String>> {
        val visible = found.filterNot { name -> name == SELF || name == PARENT }
        val isWithin = !isMore && visible.size <= limit
        return Raw.Ok(visible).takeIf { isWithin } ?: FileError.LimitExceeded.failed()
    }
}
