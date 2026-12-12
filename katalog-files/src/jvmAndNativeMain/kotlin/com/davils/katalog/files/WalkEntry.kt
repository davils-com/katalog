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

package com.davils.katalog.files

/**
 * An entry [LocalFiles.walk] reached.
 *
 * @property path the path of the entry, the start resolved with the names below it.
 * @property attributes the attributes of the entry, read without following a link unless the walk follows links.
 * @property depth how far below the start the entry lies, `0` for the start itself.
 * @since 2.0.0
 */
public class WalkEntry internal constructor(
    public val path: FilePath,
    public val attributes: FileAttributes,
    public val depth: Int,
) {
    private val facts: List<Any> get() = listOf(path, attributes, depth)

    override fun equals(other: Any?): Boolean = other is WalkEntry && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "WalkEntry(depth=$depth, type=${attributes.type})"
}
