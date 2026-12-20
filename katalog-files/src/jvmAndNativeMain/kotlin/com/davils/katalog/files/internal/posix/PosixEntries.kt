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

import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.OpenRequest
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.TimesChange

internal interface PosixEntries {
    val renameRefusals: Set<Int>

    val linkRefusals: Set<Int>

    fun openDirectory(path: String): Raw<Int>

    fun searchDirectory(path: String): Raw<Int>

    fun openDirectoryAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<Int>

    fun openFileAt(directory: Int, name: String, request: OpenRequest, mode: Int): Raw<Int>

    fun statAt(directory: Int, name: String, isFollowingLinks: Boolean): Raw<PosixStat>

    fun makeDirectoryAt(directory: Int, name: String, mode: Int): Raw<Unit>

    fun symbolicLinkAt(target: String, directory: Int, name: String): Raw<Unit>

    fun linkAt(sourceDirectory: Int, sourceName: String, directory: Int, name: String): Raw<Unit>

    fun readLinkAt(directory: Int, name: String): Raw<String>

    fun unlinkAt(directory: Int, name: String, isDirectory: Boolean): Raw<Unit>

    fun renameAt(
        directory: Int,
        name: String,
        targetDirectory: Int,
        targetName: String,
        isReplacing: Boolean
    ): Raw<Unit>

    fun names(directory: Int, limit: Int): Raw<List<String>>

    fun accessAt(directory: Int, name: String, mode: AccessMode): Raw<Boolean>

    fun changeModeAt(directory: Int, name: String, mode: Int, isFollowingLinks: Boolean): Raw<Unit>

    fun changeOwnerAt(directory: Int, name: String, user: Int, group: Int, isFollowingLinks: Boolean): Raw<Unit>

    fun setTimesAt(directory: Int, name: String, change: TimesChange, isFollowingLinks: Boolean): Raw<Unit>
}
