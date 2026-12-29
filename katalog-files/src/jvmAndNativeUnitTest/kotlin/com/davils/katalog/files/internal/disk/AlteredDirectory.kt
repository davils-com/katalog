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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.PosixPermission

internal class AlteredDirectory(
    val delegate: DirectoryHandle,
    private val alteration: Alteration,
) : DirectoryHandle by delegate {
    override fun attributes(name: String, isFollowingLinks: Boolean): Raw<FileAttributes> =
        alteration.attributes(name, delegate.attributes(name, isFollowingLinks))

    override fun openDirectory(name: String, isFollowingLinks: Boolean): Raw<DirectoryHandle> =
        delegate.openDirectory(name, isFollowingLinks).map { opened -> AlteredDirectory(opened, alteration) }

    override fun readSymbolicLink(name: String): Raw<String> =
        alteration.readSymbolicLink(name, delegate.readSymbolicLink(name))

    override fun names(limit: Int): Raw<List<String>> = alteration.names { delegate.names(limit) }

    override fun createLink(name: String, source: DirectoryHandle, sourceName: String): Raw<Unit> =
        delegate.createLink(name, unwrapped(source), sourceName)

    override fun delete(name: String, isDirectory: Boolean): Raw<Unit> =
        alteration.delete(name) { delegate.delete(name, isDirectory) }

    override fun rename(name: String, target: DirectoryHandle, targetName: String, isReplacing: Boolean): Raw<Unit> =
        alteration.rename(name) {
            delegate.rename(name = name, target = unwrapped(target), targetName = targetName, isReplacing = isReplacing)
        }

    override fun sync(): Raw<Unit> = alteration.sync { delegate.sync() }

    override fun setPermissions(name: String, permissions: Set<PosixPermission>, isFollowingLinks: Boolean): Raw<Unit> =
        alteration.setPermissions(name, permissions) { delegate.setPermissions(name, permissions, isFollowingLinks) }

    private fun unwrapped(handle: DirectoryHandle): DirectoryHandle = (handle as? AlteredDirectory)?.delegate ?: handle
}
