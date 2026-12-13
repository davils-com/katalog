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

package com.davils.katalog.local.internal.disk

import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.DiskEntry
import com.davils.katalog.files.DiskFile
import com.davils.katalog.files.DiskLink
import com.davils.katalog.files.FileChannel
import com.davils.katalog.files.FileInfo
import com.davils.katalog.files.FilePath

internal class Location(private val base: DiskDirectory, val names: List<String>) {
    private val separator: String = "${base.path.style.separator}"

    val name: String? get() = names.lastOrNull()

    fun entry(): DiskEntry = base.entry(textOf(names))

    suspend fun info(): FileInfo = entry().info()

    suspend fun infoOrNull(): FileInfo? = entry().infoOrNull()

    suspend fun target(): FilePath = link().target()

    suspend fun <T> reading(block: suspend (FileChannel) -> T): T {
        val file = file()
        return file.open().use { channel -> block(channel) }
    }

    fun file(): DiskFile = base.file(textOf(names))

    fun directory(): DiskDirectory = base.directory(textOf(names))

    fun link(): DiskLink = base.link(textOf(names))

    fun parent(): DiskDirectory = base.directory(textOf(names.dropLast(1)))

    fun sibling(name: String): DiskFile = base.file(textOf(names.dropLast(1) + name))

    private fun textOf(parts: List<String>): String = parts.joinToString(separator = separator)
}
