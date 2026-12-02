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

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebLimits

internal object OpfsNames {
    private const val SEPARATORS: String = """/\"""
    private val dotNames: Set<String> = setOf(".", "..")

    fun isValid(name: String): Boolean {
        val isBounded = name.length in 1..WebLimits.MAX_ENTRY_NAME_LENGTH
        return isBounded && name !in dotNames && name.none(::isForbidden) && Utf16.isWellFormed(name)
    }

    private fun isForbidden(character: Char): Boolean = character.isISOControl() || character in SEPARATORS
}
