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

package com.davils.katalog.archive

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * An entry of an archive that was left out because its name is unsafe.
 *
 * The [name] is the name as the archive stores it and may be hostile: a caller that shows it escapes it, as
 * [toString] does with `SafeText` of Kore.
 *
 * @property position the place of the entry in the central directory, counted from `0`. Two entries of one name
 * are told apart by their position.
 * @property name the decoded name of the entry, unescaped.
 * @property reason why the entry was skipped.
 * @since 1.0.0
 */
public class SkippedEntry internal constructor(
    public val position: Int,
    public val name: String,
    public val reason: UnsafeEntryReason,
) {
    private val facts: List<Any> get() = listOf(position, name, reason)

    override fun equals(other: Any?): Boolean = other is SkippedEntry && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    @OptIn(DavilsInternal::class)
    override fun toString(): String = "SkippedEntry(position=$position, name=${SafeText.quoted(name)}, reason=$reason)"
}
