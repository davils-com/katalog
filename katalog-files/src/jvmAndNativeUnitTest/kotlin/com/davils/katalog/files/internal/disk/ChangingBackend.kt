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

import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.FileType
import com.davils.katalog.files.PathStyle

internal fun directoryOf(key: String): Raw<DirectoryHandle> =
    Raw.Ok(FakeDirectory(found = Raw.Ok(attributesOf(type = FileType.Directory, key = FileKey(key)))))

internal class ChangingBackend(
    private val delegate: FileBackend = FakeBackend(PathStyle.Posix),
) : FileBackend by delegate {
    var found: Raw<DirectoryHandle> = directoryOf("1:1")

    override fun searchDirectory(path: FilePath): Raw<DirectoryHandle> = found
}
