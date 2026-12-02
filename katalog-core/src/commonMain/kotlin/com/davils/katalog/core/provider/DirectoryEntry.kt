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

package com.davils.katalog.core.provider

import com.davils.katalog.core.file.FileAttributes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * One entry of a listing of a [FileProvider]: a name directly below the listed directory and its attributes.
 *
 * The file system takes only names that are single names of a path, see `RelativePath`; an entry with any other
 * name, such as one holding a control character, is left out of the snapshot and counted as a refusal.
 *
 * @property name the name of the entry.
 * @property attributes the attributes of the entry.
 * @since 1.0.0
 */
public class DirectoryEntry(public val name: String, public val attributes: FileAttributes) {
    private val facts: List<Any> get() = listOf(name, attributes)

    override fun equals(other: Any?): Boolean = other is DirectoryEntry && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the entry with its name escaped and shortened by `SafeText`.
     *
     * @return the entry.
     * @since 1.0.0
     */
    override fun toString(): String = "DirectoryEntry(${SafeText.quoted(name)}, ${attributes.kind})"
}
