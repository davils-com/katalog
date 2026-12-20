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
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull

private const val EXTENDED: String = """\\?\"""
private const val EXTENDED_UNC: String = """\\?\UNC\"""
private const val UNC: String = """\\"""

internal class NtDisk(api: NtApi) {
    private val calls = NtCalls(api)

    fun openDirectory(path: FilePath): Raw<DirectoryHandle> = directoryOf(rootOf(path, isSearching = false))

    fun searchDirectory(path: FilePath): Raw<DirectoryHandle> =
        openDirectory(path).recover(FileError.AccessDenied) { directoryOf(rootOf(path, isSearching = true)) }

    private fun directoryOf(opened: Raw<Long>): Raw<DirectoryHandle> {
        val vetted = opened.then { root ->
            calls.vetted(
                root,
            ) { stat -> NtRefusals.directory(stat, isFollowingLinks = true) }
        }
        return vetted.map { root -> NtDirectory(calls, root) }
    }

    fun realPath(path: FilePath): Raw<FilePath> = rootOf(path, isSearching = false).then { root ->
        try {
            pathOf(root)
        } finally {
            calls.api.close(root)
        }
    }

    fun pathOf(handle: Long): Raw<FilePath> = calls.finalPath(handle).then(::parsed)

    fun isDirectory(path: FilePath): Boolean {
        val opened = openDirectory(path)
        opened.valueOrNull()?.close()
        return opened is Raw.Ok
    }

    private fun rootOf(path: FilePath, isSearching: Boolean): Raw<Long> {
        val isUsable = path.style == PathStyle.Windows && path.isAbsolute
        if (!isUsable) return FileError.InvalidPath.failed()
        return NtErrors.decoded(calls.api.openRoot(path.toString(), isSearching))
    }

    private fun parsed(text: String): Raw<FilePath> {
        val isUnc = text.startsWith(EXTENDED_UNC)
        val plain = (UNC + text.removePrefix(EXTENDED_UNC)).takeIf { isUnc } ?: text.removePrefix(EXTENDED)
        val path = FilePath.parseOrNull(plain, PathStyle.Windows) ?: return FileError.InvalidPath.failed()
        return Raw.Ok(path)
    }
}
