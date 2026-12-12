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
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed

private const val SELF: String = "."
private const val PARENT: String = ".."

internal object NtNames {
    fun entry(name: String): Raw<String> = checked(name, self = null)

    fun created(name: String): Raw<String> = checked(name, self = FileError.AlreadyExists)

    fun changed(name: String): Raw<String> = checked(name, self = FileError.InvalidPath)

    private fun checked(name: String, self: FileError?): Raw<String> {
        val isSelf = name == SELF
        val isSingle = name != PARENT && FilePath.problemOfName(name, PathStyle.Windows) == null
        val refusal = self.takeIf { isSelf } ?: FileError.InvalidPath.takeUnless { isSingle }
        return refusal?.failed() ?: Raw.Ok(name.takeUnless { isSelf }.orEmpty())
    }
}
