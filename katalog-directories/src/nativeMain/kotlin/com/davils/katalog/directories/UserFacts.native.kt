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

@file:OptIn(ExperimentalNativeApi::class)

package com.davils.katalog.directories

import com.davils.kore.core.processVariable
import kotlin.experimental.ExperimentalNativeApi

private const val POSIX_HOME: String = "HOME"
private const val WINDOWS_HOME: String = "USERPROFILE"
private const val POSIX_TEMPORARY: String = "TMPDIR"
private const val WINDOWS_TEMPORARY: String = "TEMP"
private const val POSIX_TEMPORARY_FALLBACK: String = "/tmp"

private val isWindows: Boolean
    get() = Platform.osFamily == OsFamily.WINDOWS

internal actual fun observedHome(): String? = when (isWindows) {
    true -> processVariable(WINDOWS_HOME)
    false -> processVariable(POSIX_HOME)
}

internal actual fun observedTemporaryDirectory(): String? = when (isWindows) {
    true -> processVariable(WINDOWS_TEMPORARY)
    false -> processVariable(POSIX_TEMPORARY) ?: POSIX_TEMPORARY_FALLBACK
}
