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

/**
 * A file store, a mounted file system or a volume, the counterpart of `java.nio.file.FileStore`.
 *
 * The space is a snapshot taken when the store was read.
 *
 * @property name the name of the store, such as the device of a mount or the label of a volume.
 * @property type the type of the store, such as `ext4`, `apfs` or `NTFS`, or an empty text where none is known.
 * @property isReadOnly whether the store is mounted read-only.
 * @property totalSpace the size of the store in bytes.
 * @property usableSpace the bytes the running program may still write.
 * @property unallocatedSpace the bytes no file uses.
 * @since 2.0.0
 */
public class FileStore internal constructor(
    public val name: String,
    public val type: String,
    public val isReadOnly: Boolean,
    public val totalSpace: Long,
    public val usableSpace: Long,
    public val unallocatedSpace: Long,
) {
    private val facts: List<Any> get() = listOf(name, type, isReadOnly, totalSpace, usableSpace, unallocatedSpace)

    override fun equals(other: Any?): Boolean = other is FileStore && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FileStore(name=${SafeText.quoted(name)}, type=${SafeText.quoted(type)}, " +
        "isReadOnly=$isReadOnly, totalSpace=$totalSpace, usableSpace=$usableSpace)"
}
