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

import com.davils.katalog.files.PathStyle
import com.davils.kore.core.identity.UuidV4

private const val STAGING_PREFIX: String = ".staged-"
private const val STAGING_SUFFIX: String = ".tmp"
private const val DASH: String = "-"

internal object StagingNames {
    fun next(): String = STAGING_PREFIX + token() + STAGING_SUFFIX

    fun token(): String {
        val text = UuidV4.random().toString()
        return text.replace(oldValue = DASH, newValue = "")
    }
}

internal val PathStyle.lineSeparator: String
    get() = when (this) {
        PathStyle.Posix -> "\n"
        PathStyle.Windows -> "\r\n"
    }
