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

package com.davils.katalog.directories

private val DEVICES: Set<String> = setOf("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$", "CLOCK$")
private val NUMBERED_DEVICES: Set<String> = setOf("COM", "LPT")
private const val DEVICE_DIGITS: String = "0123456789¹²³"
private const val NUMBERED_LENGTH: Int = 4

internal object WindowsNames {
    fun isReserved(name: String): Boolean {
        val stem = name.substringBefore('.').trimEnd(' ')
        val upper = stem.uppercase()
        return upper in DEVICES || isNumberedDevice(upper)
    }

    private fun isNumberedDevice(stem: String): Boolean = stem.length == NUMBERED_LENGTH &&
        stem.take(
            NUMBERED_LENGTH - 1,
        ) in NUMBERED_DEVICES &&
        stem.last() in DEVICE_DIGITS
}
