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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.host.OpenMode

internal object Requests {
    private const val SYNC: Int = WindowsConstants.FILE_SYNCHRONOUS_IO_NONALERT
    private const val LINK: Int = WindowsConstants.FILE_OPEN_REPARSE_POINT
    private const val READ_ATTRIBUTES: Int = WindowsConstants.FILE_READ_ATTRIBUTES or WindowsConstants.SYNCHRONIZE

    val attributes: OpenRequest = OpenRequest(
        access = READ_ATTRIBUTES,
        disposition = WindowsConstants.FILE_OPEN,
        options = LINK or SYNC,
        objectAttributes = 0,
    )

    val attributesWithOwner: OpenRequest = OpenRequest(
        access = READ_ATTRIBUTES or WindowsConstants.READ_CONTROL,
        disposition = WindowsConstants.FILE_OPEN,
        options = LINK or SYNC,
        objectAttributes = 0,
    )

    val attributesWritable: OpenRequest = OpenRequest(
        access = READ_ATTRIBUTES or WindowsConstants.FILE_WRITE_ATTRIBUTES,
        disposition = WindowsConstants.FILE_OPEN,
        options = LINK or SYNC,
        objectAttributes = 0,
    )

    val directory: OpenRequest = OpenRequest(
        access = READ_ATTRIBUTES or WindowsConstants.FILE_READ_DATA or WindowsConstants.FILE_TRAVERSE,
        disposition = WindowsConstants.FILE_OPEN,
        options = WindowsConstants.FILE_DIRECTORY_FILE or LINK or SYNC,
        objectAttributes = 0,
    )

    val newDirectory: OpenRequest = OpenRequest(
        access = READ_ATTRIBUTES or WindowsConstants.FILE_READ_DATA,
        disposition = WindowsConstants.FILE_CREATE,
        options = WindowsConstants.FILE_DIRECTORY_FILE or SYNC,
        objectAttributes = 0,
    )

    val newLink: OpenRequest = OpenRequest(
        access = READ_ATTRIBUTES or WindowsConstants.FILE_WRITE_DATA or WindowsConstants.FILE_WRITE_ATTRIBUTES or
            WindowsConstants.DELETE,
        disposition = WindowsConstants.FILE_CREATE,
        options = WindowsConstants.FILE_NON_DIRECTORY_FILE or LINK or SYNC,
        objectAttributes = 0,
    )

    fun file(mode: OpenMode): OpenRequest {
        val writing = WindowsConstants.FILE_WRITE_DATA or WindowsConstants.FILE_APPEND_DATA or
            WindowsConstants.FILE_WRITE_ATTRIBUTES
        val appending = WindowsConstants.FILE_APPEND_DATA or WindowsConstants.FILE_WRITE_ATTRIBUTES
        val reading = READ_ATTRIBUTES or WindowsConstants.FILE_READ_DATA or (writing.takeIf { mode.isWriting } ?: 0)
        val access = (READ_ATTRIBUTES or appending).takeIf { mode.isAppending } ?: reading
        return OpenRequest(
            access = access,
            disposition = dispositionOf(mode),
            options = WindowsConstants.FILE_NON_DIRECTORY_FILE or LINK or SYNC,
            objectAttributes = 0,
        )
    }

    fun removal(kind: NodeKind): OpenRequest {
        val shape = mapOf(
            NodeKind.Directory to WindowsConstants.FILE_DIRECTORY_FILE,
            NodeKind.File to WindowsConstants.FILE_NON_DIRECTORY_FILE,
        )
        return OpenRequest(
            access = READ_ATTRIBUTES or WindowsConstants.DELETE,
            disposition = WindowsConstants.FILE_OPEN,
            options = (shape[kind] ?: 0) or LINK or SYNC,
            objectAttributes = 0,
        )
    }

    private fun dispositionOf(mode: OpenMode): Int = when (mode) {
        OpenMode.Read, OpenMode.ReadWrite -> WindowsConstants.FILE_OPEN
        OpenMode.CreateNew -> WindowsConstants.FILE_CREATE
        OpenMode.OpenOrCreate, OpenMode.Append -> WindowsConstants.FILE_OPEN_IF
    }
}
