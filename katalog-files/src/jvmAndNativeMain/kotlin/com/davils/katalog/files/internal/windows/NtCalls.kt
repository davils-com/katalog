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
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.then
import kotlin.concurrent.Volatile

private const val NO_DESCRIPTOR: String = ""

internal class NtCalls(val api: NtApi) {
    @Volatile
    private var linkAttributes: Int = NtConstants.OBJ_CASE_INSENSITIVE or NtConstants.OBJ_DONT_REPARSE

    fun opened(parent: Long, name: String, request: NtRequest, descriptor: String): Raw<Long> {
        val isLinkOpened = request.options and NtConstants.FILE_OPEN_REPARSE_POINT != 0
        val attributes = linkAttributes.takeIf { isLinkOpened } ?: NtConstants.OBJ_CASE_INSENSITIVE
        val first = attempt(
            parent = parent,
            name = name,
            request = request,
            attributes = attributes,
            descriptor = descriptor,
        )
        val isRefusedFlag = NtErrors.codeOf(first) == NtErrors.ERROR_INVALID_PARAMETER &&
            attributes and NtConstants.OBJ_DONT_REPARSE != 0
        if (!isRefusedFlag) return NtErrors.decoded(first)
        linkAttributes = NtConstants.OBJ_CASE_INSENSITIVE
        val second = attempt(
            parent = parent,
            name = name,
            request = request,
            attributes = NtConstants.OBJ_CASE_INSENSITIVE,
            descriptor = descriptor,
        )
        return NtErrors.decoded(second)
    }

    fun descriptor(isOwnerOnly: Boolean, isDirectory: Boolean): Raw<String> {
        if (!isOwnerOnly) return Raw.Ok(NO_DESCRIPTOR)
        val sid = NtQueries.text(NtConstants.SID_CHARACTERS) { target -> api.currentUserSid(target) }
        return sid.then { found ->
            NtOwnerOnly.of(found, isDirectory)?.let { text -> Raw.Ok(text) } ?: FileError.AccessDenied.failed()
        }
    }

    fun vetted(handle: Long, refusal: (NtStat) -> FileError?): Raw<Long> {
        val checked = NtQueries.stat(api, handle).then { stat -> refusal(stat)?.failed() ?: Raw.Ok(handle) }
        if (checked is Raw.Failed) api.close(handle)
        return checked
    }

    fun linked(entry: Long, record: ByteArray): Raw<Unit> {
        val written = NtErrors.unit(api.writeReparse(entry, record, record.size))
        if (written is Raw.Failed) api.dispose(entry)
        api.close(entry)
        return written
    }

    fun truncated(entry: Long, isTruncating: Boolean): Raw<Long> {
        if (!isTruncating) return Raw.Ok(entry)
        val truncated = NtErrors.unit(api.truncate(handle = entry, size = 0))
        if (truncated is Raw.Failed) api.close(entry)
        return truncated.map { entry }
    }

    fun finalPath(handle: Long): Raw<String> =
        NtQueries.text(NtConstants.PATH_CHARACTERS) { target -> api.finalPath(handle, target) }

    private fun attempt(parent: Long, name: String, request: NtRequest, attributes: Int, descriptor: String): Long =
        api.openBeneath(
            parent = parent,
            name = name,
            request = request.copy(objectAttributes = attributes),
            descriptor = descriptor,
        )
}
