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

@file:OptIn(ExperimentalForeignApi::class, DavilsInternal::class)

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileError
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.windows.ERROR_INSUFFICIENT_BUFFER
import platform.windows.LookupAccountNameW

@DavilsPlatformBinding
internal object WindowsAccounts {
    fun unsupportedChange(owner: String?, group: String?): Raw<Unit> {
        val known = listOfNotNull(
            owner,
            group,
        ).fold<String, Raw<Unit>>(Raw.Ok(Unit)) { outcome, name -> outcome.then { known(name) } }
        return known.then { FileError.Unsupported.failed() }
    }

    private fun known(name: String): Raw<Unit> = memScoped {
        val sidSize = alloc<UIntVar>()
        val domainSize = alloc<UIntVar>()
        val use = alloc<UIntVar>()
        LookupAccountNameW(null, name, null, sidSize.ptr, null, domainSize.ptr, use.ptr)
        val code = WindowsErrors.code()
        Raw.Ok(Unit).takeIf { code == ERROR_INSUFFICIENT_BUFFER } ?: WindowsErrors.failed(code)
    }
}
