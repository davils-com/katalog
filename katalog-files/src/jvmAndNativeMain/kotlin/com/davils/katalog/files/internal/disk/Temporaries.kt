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

import com.davils.katalog.files.DiskLimits
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath

private const val SAMPLE_TOKEN: String = "00000000000000000000000000000000"

internal object Temporaries {
    fun created(base: Spot, prefix: String, suffix: String, create: (DirectoryHandle, String) -> Raw<Unit>): Raw<Spot> {
        val isShort = prefix.length <= DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH &&
            suffix.length <= DiskLimits.MAX_TEMPORARY_AFFIX_LENGTH
        val isName = FilePath.problemOfName(prefix + SAMPLE_TOKEN + suffix, base.path.style) == null
        if (!isShort || !isName) return FileError.InvalidPath.failed()
        var attempt = 0
        var outcome: Raw<Spot> = FileError.AlreadyExists.failed()
        while (outcome.errorOrNull() == FileError.AlreadyExists && attempt < DiskLimits.MAX_TEMPORARY_ATTEMPTS) {
            attempt++
            val spot = base.child(prefix + StagingNames.token() + suffix)
            outcome = spot.located { parent, name -> create(parent, name) }.map { spot }
        }
        return outcome
    }
}
