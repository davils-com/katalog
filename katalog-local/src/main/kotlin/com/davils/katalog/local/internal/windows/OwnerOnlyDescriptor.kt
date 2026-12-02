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

package com.davils.katalog.local.internal.windows

private const val MAX_SID_LENGTH: Int = 184
private const val SID_PREFIX: String = "S-1-"
private const val INHERITED: String = "OICI"

internal object OwnerOnlyDescriptor {
    fun of(sid: String, isDirectory: Boolean): String? {
        if (!isSid(sid)) return null
        val inheritance = INHERITED.takeIf { isDirectory }.orEmpty()
        return "D:P(A;$inheritance;FA;;;$sid)(A;$inheritance;FA;;;SY)"
    }

    fun isSid(text: String): Boolean {
        val tail = text.removePrefix(SID_PREFIX)
        val isShaped = text.length <= MAX_SID_LENGTH && text.startsWith(SID_PREFIX) && tail.isNotEmpty()
        return isShaped &&
            tail.all { character -> character in '0'..'9' || character == '-' } &&
            tail.split('-').none { part -> part.isEmpty() }
    }
}
