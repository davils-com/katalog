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
import com.davils.katalog.files.internal.disk.AccessMode
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import platform.posix.EINVAL
import platform.posix.F_OK
import platform.posix.R_OK
import platform.posix.W_OK
import platform.posix.X_OK

private val accessModes: Map<AccessMode, Int> = mapOf(
    AccessMode.Read to R_OK,
    AccessMode.Write to W_OK,
    AccessMode.Execute to X_OK,
)
private val deniedAccess: Set<FileError> = setOf(FileError.AccessDenied, FileError.ReadOnlyStore)

internal fun accessBits(mode: AccessMode): Int = accessModes[mode] ?: F_OK

internal fun accessOf(result: Long): Raw<Boolean> {
    val failure = LibcErrors.failed()
    val isGranted = result == 0L
    val isDenied = !isGranted && failure.error in deniedAccess
    return Raw.Ok(isGranted).takeIf { isGranted || isDenied } ?: failure
}

internal fun linkTargetOf(read: Long, buffer: CPointer<ByteVar>, size: Int): Raw<String> {
    val failed = linkFailure(LibcErrors.failed()).takeIf { read < 0 }
    val failure = failed ?: FileError.NameTooLong.failed().takeIf { read >= size }
    return failure ?: Raw.Ok(buffer.readBytes(read.toInt()).decodeToString())
}

private fun linkFailure(failure: Raw.Failed): Raw.Failed {
    val isNoLink = failure.code == EINVAL
    return FileError.NotLink.failed(failure.code).takeIf { isNoLink } ?: failure
}
