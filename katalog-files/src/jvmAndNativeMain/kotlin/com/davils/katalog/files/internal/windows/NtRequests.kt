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

import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest

private const val SYNC: Int = NtConstants.FILE_SYNCHRONOUS_IO_NONALERT
private const val LINK: Int = NtConstants.FILE_OPEN_REPARSE_POINT
private const val READ_ATTRIBUTES: Int = NtConstants.FILE_READ_ATTRIBUTES or NtConstants.SYNCHRONIZE
private const val WRITING: Int =
    NtConstants.FILE_WRITE_DATA or NtConstants.FILE_APPEND_DATA or NtConstants.FILE_WRITE_ATTRIBUTES
private const val APPENDING: Int = NtConstants.FILE_APPEND_DATA or NtConstants.FILE_WRITE_ATTRIBUTES

internal object NtRequests {
    private val probeRights: Map<AccessMode, Int> = mapOf(
        AccessMode.Read to NtConstants.FILE_READ_DATA,
        AccessMode.Write to NtConstants.FILE_WRITE_DATA,
        AccessMode.Execute to NtConstants.FILE_EXECUTE,
    )

    val newDirectory: NtRequest = NtRequest(
        access = READ_ATTRIBUTES,
        disposition = NtConstants.FILE_CREATE,
        options = NtConstants.FILE_DIRECTORY_FILE or LINK or SYNC,
        objectAttributes = 0,
    )

    val removal: NtRequest = existing(access = READ_ATTRIBUTES or NtConstants.DELETE, options = LINK or SYNC)

    val linkSource: NtRequest = existing(
        access = READ_ATTRIBUTES or NtConstants.FILE_WRITE_ATTRIBUTES,
        options = NtConstants.FILE_NON_DIRECTORY_FILE or LINK or SYNC,
    )

    fun attributes(isFollowingLinks: Boolean): NtRequest =
        existing(access = READ_ATTRIBUTES, options = SYNC or linkOf(isFollowingLinks))

    fun ownedAttributes(isFollowingLinks: Boolean): NtRequest = existing(
        access = READ_ATTRIBUTES or NtConstants.READ_CONTROL,
        options = SYNC or linkOf(isFollowingLinks),
    )

    fun writableAttributes(isFollowingLinks: Boolean): NtRequest = existing(
        access = READ_ATTRIBUTES or NtConstants.FILE_WRITE_ATTRIBUTES,
        options = SYNC or linkOf(isFollowingLinks),
    )

    fun directory(isFollowingLinks: Boolean): NtRequest = existing(
        access = READ_ATTRIBUTES or NtConstants.FILE_READ_DATA or NtConstants.FILE_TRAVERSE,
        options = NtConstants.FILE_DIRECTORY_FILE or SYNC or linkOf(isFollowingLinks),
    )

    fun probe(mode: AccessMode): NtRequest =
        existing(access = probeRights.getValue(mode) or NtConstants.SYNCHRONIZE, options = SYNC)

    fun newLink(isDirectory: Boolean): NtRequest {
        val shape = NtConstants.FILE_DIRECTORY_FILE.takeIf { isDirectory } ?: NtConstants.FILE_NON_DIRECTORY_FILE
        val access = READ_ATTRIBUTES or NtConstants.FILE_WRITE_DATA or NtConstants.FILE_WRITE_ATTRIBUTES or
            NtConstants.DELETE
        return NtRequest(
            access = access,
            disposition = NtConstants.FILE_CREATE,
            options = shape or LINK or SYNC,
            objectAttributes = 0,
        )
    }

    fun file(request: OpenRequest): NtRequest {
        val reading = NtConstants.FILE_READ_DATA.takeIf { request.isReading } ?: 0
        val isOverwriting = request.isWriting && !request.isAppending
        val writing = WRITING.takeIf { isOverwriting } ?: APPENDING.takeIf { request.isAppending } ?: 0
        val isSyncing = request.isSyncing || request.isDataSyncing
        val through = NtConstants.FILE_WRITE_THROUGH.takeIf { isSyncing } ?: 0
        return NtRequest(
            access = READ_ATTRIBUTES or reading or writing,
            disposition = dispositionOf(request),
            options = NtConstants.FILE_NON_DIRECTORY_FILE or SYNC or through or linkOf(request.isFollowingLinks),
            objectAttributes = 0,
        )
    }

    private fun dispositionOf(request: OpenRequest): Int = NtConstants.FILE_CREATE.takeIf { request.isExclusive }
        ?: NtConstants.FILE_OPEN_IF.takeIf { request.isCreating }
        ?: NtConstants.FILE_OPEN

    private fun existing(access: Int, options: Int): NtRequest = NtRequest(
        access = access,
        disposition = NtConstants.FILE_OPEN,
        options = options,
        objectAttributes = 0,
    )

    private fun linkOf(isFollowingLinks: Boolean): Int = LINK.takeUnless { isFollowingLinks } ?: 0
}
