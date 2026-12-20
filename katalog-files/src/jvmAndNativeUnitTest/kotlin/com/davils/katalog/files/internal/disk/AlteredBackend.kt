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

import com.davils.katalog.files.Disk
import com.davils.katalog.files.FilePath

internal class AlteredBackend(
    private val delegate: FileBackend,
    private val alteration: Alteration,
) : FileBackend by delegate {
    override val isReplacingOpenFiles: Boolean get() = alteration.isReplacingOpenFiles && delegate.isReplacingOpenFiles

    override fun openDirectory(path: FilePath): Raw<DirectoryHandle> =
        delegate.openDirectory(path).map { opened -> AlteredDirectory(opened, alteration) }

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> =
        delegate.searchDirectory(path).map { opened -> AlteredDirectory(opened, alteration) }

    override fun isSameFile(first: FilePath, second: FilePath): Raw<Boolean> =
        alteration.sameFile(first, second) { delegate.isSameFile(first = first, second = second) }
}

internal fun Disk.altered(alteration: Alteration): Disk =
    Disk(configuration = configuration, backend = AlteredBackend(backend, alteration))
