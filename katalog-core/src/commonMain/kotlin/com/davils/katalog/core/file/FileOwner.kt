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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.core.file

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val NONE: String = "none"

/**
 * The owner of an entry as its provider names it.
 *
 * @property user the name of the user who owns the entry.
 * @property group the name of the group that owns the entry, or `null` if the provider has none.
 * @since 1.0.0
 */
public class FileOwner(public val user: String, public val group: String? = null) {
    private val facts: List<Any?> get() = listOf(user, group)

    override fun equals(other: Any?): Boolean = other is FileOwner && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the owner with both names escaped and shortened by `SafeText`.
     *
     * @return the owner.
     * @since 1.0.0
     */
    override fun toString(): String = "FileOwner(user=${SafeText.quoted(user)}, group=${shownGroup()})"

    private fun shownGroup(): String {
        val name = group ?: return NONE
        return SafeText.quoted(name)
    }
}
