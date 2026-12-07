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

package com.davils.katalog.core.internal.snapshot

private const val KEY_SEPARATOR: Char = '/'

internal class Forgotten(entries: List<Remembered>) {
    private val entries: List<Remembered> = entries.sortedBy { entry -> entry.key }

    val size: Int get() = entries.size

    fun recall(folded: String): Remembered? {
        val index = entries.binarySearch { entry -> entry.key.compareTo(folded) }
        return entries.getOrNull(index)
    }

    fun below(folded: String): Forgotten? {
        val prefix = folded + KEY_SEPARATOR
        val moved = entries
            .filter { entry -> entry.key.startsWith(prefix) }
            .map { (key, stamp, attributes) -> Remembered(key.substring(prefix.length), stamp, attributes) }
        return Forgotten(moved).takeIf { moved.isNotEmpty() }
    }

    companion object {
        fun key(parent: String, folded: String): String {
            if (parent.isEmpty()) return folded
            return parent + KEY_SEPARATOR + folded
        }
    }
}
