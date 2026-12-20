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
package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import kotlin.time.Instant

internal const val NOT_PERMITTED: Int = 1
internal const val MISSING: Int = 2
internal const val EXISTING: Int = 17
internal const val INVALID: Int = 22
internal const val NO_CALL: Int = 38
internal const val NOT_SUPPORTED: Int = 95
internal const val RENAME: String = "rename"
internal const val STAT: String = "stat"
internal const val LINK: String = "link"
internal const val UNLINK: String = "unlink"

internal class FakePosixEntries(
    private val renamedExclusively: Raw<Unit>? = null,
    private val linking: Raw<Unit>? = null,
    private val unlinking: Raw<Unit>? = null,
) : PosixEntries {
    val entries: MutableMap<String, String> = mutableMapOf()
    val types: MutableMap<String, FileType> = mutableMapOf()
    val calls: MutableList<String> = mutableListOf()

    override val renameRefusals: Set<Int> = setOf(INVALID, NO_CALL)

    override val linkRefusals: Set<Int> = setOf(NOT_PERMITTED, NOT_SUPPORTED)

    fun put(name: String, content: String, type: FileType = FileType.RegularFile) {
        entries[name] = content
        types[name] = type
    }

    override fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean,
    ): Raw<Unit> {
        calls.add(RENAME)
        val refused = renamedExclusively.takeUnless { isReplacing }
        return refused ?: moved(from = name, to = targetName)
    }

    override fun statAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<PosixStat> {
        calls.add(STAT)
        val type = types[name] ?: return FileError.NotFound.failed(MISSING)
        return Raw.Ok(statOf(type))
    }

    override fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit> {
        calls.add(LINK)
        val outcome = linking ?: FileError.AlreadyExists.failed(EXISTING).takeIf { name in entries }
        return outcome ?: copied(from = sourceName, to = name)
    }

    override fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit> {
        calls.add(UNLINK)
        val outcome = unlinking ?: FileError.NotFound.failed(MISSING).takeUnless { name in entries }
        return outcome ?: removed(name)
    }

    override fun openDirectory(path: String): Raw<Int> = FileError.Unsupported.failed()

    override fun searchDirectory(path: String): Raw<Int> = FileError.Unsupported.failed()

    override fun openDirectoryAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<Int> =
        FileError.Unsupported.failed()

    override fun openFileAt(directory: Int, name: String, request: OpenRequest, mode: Int): Raw<Int> =
        FileError.Unsupported.failed()

    override fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit> = FileError.Unsupported.failed()

    override fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun readLinkAt(directory: Int, name: String): Raw<String> = FileError.Unsupported.failed()

    override fun names(directory: Int, limit: Int): Raw<List<String>> = Raw.Ok(entries.keys.sorted())

    override fun accessAt(directory: Int, name: String, mode: AccessMode): Raw<Boolean> = FileError.Unsupported.failed()

    override fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit> =
        FileError.Unsupported.failed()

    override fun changeOwnerAt(
        directory: Int,
        name: String,
        user: Int,
        group: Int,
        isFollowingLinks: Boolean,
    ): Raw<Unit> = FileError.Unsupported.failed()

    override fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit> =
        FileError.Unsupported.failed()

    private fun moved(from: String, to: String): Raw<Unit> = copied(from, to).also { removed(from) }

    private fun copied(from: String, to: String): Raw<Unit> {
        entries[to] = entries.getValue(from)
        types[to] = types.getValue(from)
        return done
    }

    private fun removed(name: String): Raw<Unit> {
        entries.remove(name)
        types.remove(name)
        return done
    }

    private fun statOf(type: FileType): PosixStat = PosixStat(
        type = type,
        mode = 0,
        size = 0,
        lastModified = Instant.fromEpochSeconds(0),
        lastAccess = Instant.fromEpochSeconds(0),
        creation = null,
        device = 1,
        inode = 1,
        user = 0,
        group = 0,
        linkCount = 1,
    )
}
