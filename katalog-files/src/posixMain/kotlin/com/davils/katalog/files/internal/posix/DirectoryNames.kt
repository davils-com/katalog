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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.toKString
import platform.posix.closedir
import platform.posix.dup
import platform.posix.fdopendir
import platform.posix.readdir
import platform.posix.rewinddir

private const val CURRENT: String = "."
private const val PARENT: String = ".."

internal fun namesOf(directory: Int, limit: Int): Raw<List<String>> {
    val copy = dup(directory)
    if (copy < 0) return LibcErrors.failed()
    return listed(copy, limit)
}

private fun listed(copy: Int, limit: Int): Raw<List<String>> {
    val stream = fdopendir(copy)
    if (stream == null) {
        val failure = LibcErrors.failed()
        platform.posix.close(copy)
        return failure
    }
    try {
        rewinddir(stream)
        val names = ArrayList<String>()
        var entry = readdir(stream)
        while (entry != null && names.size <= limit) {
            val name = entry[0].d_name.toKString()
            if (name != CURRENT && name != PARENT) names.add(name)
            entry = readdir(stream)
        }
        return Raw.Ok(names).takeIf { names.size <= limit } ?: FileError.LimitExceeded.failed()
    } finally {
        closedir(stream)
    }
}
