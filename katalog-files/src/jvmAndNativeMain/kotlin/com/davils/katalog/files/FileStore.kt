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

package com.davils.katalog.files

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

internal class FileStore(
    val name: String,
    val type: String,
    val isReadOnly: Boolean,
    val totalSpace: Long,
    val usableSpace: Long,
    val unallocatedSpace: Long,
) {
    private val facts: List<Any> get() = listOf(name, type, isReadOnly, totalSpace, usableSpace, unallocatedSpace)

    override fun equals(other: Any?): Boolean = other is FileStore && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FileStore(name=${SafeText.quoted(name)}, type=${SafeText.quoted(type)}, " +
        "isReadOnly=$isReadOnly, totalSpace=$totalSpace, usableSpace=$usableSpace)"
}
