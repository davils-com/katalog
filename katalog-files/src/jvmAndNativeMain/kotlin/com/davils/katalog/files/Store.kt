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
import com.davils.kore.core.size.DataSize
import com.davils.kore.core.text.SafeText

/**
 * A file store of the disk, a mounted volume or drive, returned by [Disk.store], the counterpart of
 * `java.nio.file.FileStore`: `disk.store(path).free >= 1.gibibytes`.
 *
 * The space is a snapshot taken when the store was read. It is immutable and safe to share between threads.
 *
 * @since 2.0.0
 */
public class Store internal constructor(private val store: FileStore) {
    /**
     * The name of the store, such as the device or the label of the volume.
     *
     * @since 2.0.0
     */
    public val name: String get() = store.name

    /**
     * The type of the file system, such as `ext4`, `apfs` or `NTFS`.
     *
     * @since 2.0.0
     */
    public val type: String get() = store.type

    /**
     * The size of the store.
     *
     * @since 2.0.0
     */
    public val total: DataSize get() = DataSize(store.totalSpace)

    /**
     * The space no file takes, some of which the system may keep for itself.
     *
     * @since 2.0.0
     */
    public val free: DataSize get() = DataSize(store.unallocatedSpace)

    /**
     * The space the running program may still fill, its quota taken into account.
     *
     * @since 2.0.0
     */
    public val usable: DataSize get() = DataSize(store.usableSpace)

    /**
     * Whether the store is mounted read-only.
     *
     * @since 2.0.0
     */
    public val isReadOnly: Boolean get() = store.isReadOnly

    override fun equals(other: Any?): Boolean = other is Store && store == other.store

    override fun hashCode(): Int = store.hashCode()

    override fun toString(): String = "Store(name=${SafeText.quoted(name)}, type=${SafeText.quoted(type)}, " +
        "total=$total, free=$free, usable=$usable, isReadOnly=$isReadOnly)"
}
