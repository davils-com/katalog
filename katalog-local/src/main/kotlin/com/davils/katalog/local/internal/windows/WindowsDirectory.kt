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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.binding.NativeHandle
import com.davils.katalog.local.internal.host.DirectoryNode
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.then
import com.davils.katalog.local.internal.host.use
import com.davils.kore.core.annotation.DavilsInternal

internal class WindowsDirectory(
    private val calls: WindowsCalls,
    val handle: NativeHandle,
    val finalPath: String,
    val rootFinalPath: String,
) : DirectoryNode {
    override fun names(limit: Int): HostResult<List<String>> = calls.names(handle, limit)

    override fun attributes(): HostResult<NodeAttributes> = calls.attributes(handle)

    override fun sync(): HostResult<Unit> {
        val writable = calls.opened(parent = handle, name = "", request = SELF_FOR_WRITING, descriptor = null)
        return writable.then { opened -> opened.use { calls.unitOf(calls.api.flush(it.value)) } }
    }

    override fun close() {
        handle.close()
    }

    private companion object {
        val SELF_FOR_WRITING: OpenRequest = OpenRequest(
            access = WindowsConstants.FILE_WRITE_DATA or WindowsConstants.SYNCHRONIZE,
            disposition = WindowsConstants.FILE_OPEN,
            options = WindowsConstants.FILE_DIRECTORY_FILE or WindowsConstants.FILE_SYNCHRONOUS_IO_NONALERT,
            objectAttributes = 0,
        )
    }
}
