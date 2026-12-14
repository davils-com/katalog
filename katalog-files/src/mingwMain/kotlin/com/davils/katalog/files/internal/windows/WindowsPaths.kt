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

internal object WindowsPaths {
    private const val EXTENDED: String = """\\?\"""
    private const val EXTENDED_UNC: String = """\\?\UNC\"""
    private const val NATIVE: String = """\??\"""
    private const val UNC: String = "\\\\"
    private const val SEPARATOR: Char = '\\'
    private const val DRIVE_SEPARATOR: Char = ':'
    private const val SELF: String = "."

    fun extended(path: String): String {
        val isExtended = path.startsWith(EXTENDED)
        val isUnc = !isExtended && path.startsWith(UNC)
        val isDrive = path.length > 2 && path[1] == DRIVE_SEPARATOR && path[2] == SEPARATOR
        val unc = (EXTENDED_UNC + path.removePrefix(UNC)).takeIf { isUnc }
        val drive = (EXTENDED + path).takeIf { isDrive }
        return path.takeIf { isExtended } ?: unc ?: drive ?: path
    }

    fun native(path: String): String {
        val extended = extended(path)
        val isExtended = extended.startsWith(EXTENDED)
        return (NATIVE + extended.removePrefix(EXTENDED)).takeIf { isExtended } ?: extended
    }

    fun plain(path: String): String {
        val isUnc = path.startsWith(EXTENDED_UNC)
        return (UNC + path.removePrefix(EXTENDED_UNC)).takeIf { isUnc } ?: path.removePrefix(EXTENDED)
    }

    fun child(directory: String, name: String): String {
        if (name == SELF) return directory
        return directory.trimEnd(SEPARATOR) + SEPARATOR + name
    }

    fun parsed(text: String): Raw<FilePath> {
        val path = FilePath.parseOrNull(plain(text), PathStyle.Windows) ?: return FileError.InvalidPath.failed()
        return Raw.Ok(path)
    }
}
