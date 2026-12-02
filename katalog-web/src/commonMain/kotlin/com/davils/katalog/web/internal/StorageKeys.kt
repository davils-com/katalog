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

internal object StorageKeys {
    private const val ALPHABET: String = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.-_$:"
    private const val ALPHANUMERIC_COUNT: Int = 62

    const val MAX_FULL_KEY_LENGTH: Int = WebLimits.MAX_PREFIX_LENGTH + WebLimits.MAX_KEY_LENGTH

    fun isValidKey(key: String): Boolean = key.length in 1..WebLimits.MAX_KEY_LENGTH && key.all(::isKeyCharacter)

    fun isValidPrefix(prefix: String): Boolean {
        val isBounded = prefix.length in 1..WebLimits.MAX_PREFIX_LENGTH
        return isBounded && isAlphanumeric(prefix.first()) && prefix.all(::isKeyCharacter)
    }

    fun ownKeyOf(fullKey: String, prefix: String): String? {
        val isOwn = fullKey.startsWith(prefix)
        val key = fullKey.substring(startIndex = prefix.length.coerceAtMost(fullKey.length))
        return key.takeIf { isOwn && isValidKey(key) }
    }

    private fun isKeyCharacter(character: Char): Boolean = ALPHABET.indexOf(character) >= 0

    private fun isAlphanumeric(character: Char): Boolean = ALPHABET.indexOf(character) in 0..<ALPHANUMERIC_COUNT
}
