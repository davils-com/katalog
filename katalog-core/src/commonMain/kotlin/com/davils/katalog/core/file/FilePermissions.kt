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

package com.davils.katalog.core.file

import kotlin.jvm.JvmInline

private const val POSIX_MASK: Int = 0x1FF
private const val MASK: Int = 0x7FF
private const val WRITE_BITS: Int = 0x92
private const val OCTAL: Int = 8
private const val OCTAL_DIGITS: Int = 3
private const val NO_SYMBOL: Char = '-'

/**
 * The permissions of an entry as a set of [FilePermission] bits.
 *
 * @property bits the bits of the permissions, at most `0x7FF`.
 * @since 1.0.0
 */
@JvmInline
public value class FilePermissions(public val bits: Int) {
    init {
        require(bits and MASK.inv() == 0) { "The permission bits must fit 0x7FF" }
    }

    /**
     * The POSIX permissions that are set, in the order `rwxrwxrwx` writes them.
     *
     * @since 1.0.0
     */
    public val posix: Set<FilePermission>
        get() = FilePermission.POSIX.filterTo(LinkedHashSet()) { permission -> contains(permission) }

    /**
     * Whether the entry may not be written: it is marked read-only or nobody may write it.
     *
     * @since 1.0.0
     */
    public val isReadOnly: Boolean get() = contains(FilePermission.ReadOnly) || bits and WRITE_BITS == 0

    /**
     * Whether the entry is marked hidden.
     *
     * @since 1.0.0
     */
    public val isHidden: Boolean get() = contains(FilePermission.Hidden)

    /**
     * The POSIX bits in octal with a leading zero, such as `0644`.
     *
     * @since 1.0.0
     */
    public val octal: String get() = "0" + (bits and POSIX_MASK).toString(OCTAL).padStart(OCTAL_DIGITS, '0')

    /**
     * The POSIX bits as `ls` writes them, such as `rw-r--r--`.
     *
     * @since 1.0.0
     */
    public val symbolic: String
        get() = FilePermission.POSIX.joinToString(separator = "") { permission ->
            (permission.symbol.takeIf { contains(permission) } ?: NO_SYMBOL).toString()
        }

    /**
     * Tells whether [permission] is set.
     *
     * @param permission the permission to look for.
     * @return `true` if it is set.
     * @since 1.0.0
     */
    public operator fun contains(permission: FilePermission): Boolean = bits and permission.bit != 0

    /**
     * Returns these permissions with [permissions] set as well.
     *
     * @param permissions the permissions to set.
     * @return the extended permissions.
     * @since 1.0.0
     */
    public fun with(permissions: Collection<FilePermission>): FilePermissions =
        FilePermissions(permissions.fold(bits) { combined, permission -> combined or permission.bit })

    /**
     * Returns these permissions with [permissions] cleared.
     *
     * @param permissions the permissions to clear.
     * @return the reduced permissions.
     * @since 1.0.0
     */
    public fun without(permissions: Collection<FilePermission>): FilePermissions =
        FilePermissions(permissions.fold(bits) { combined, permission -> combined and permission.bit.inv() })

    /**
     * Returns the [symbolic] form of the POSIX bits.
     *
     * @return the symbolic form.
     * @since 1.0.0
     */
    override fun toString(): String = symbolic

    /**
     * Creates and parses permissions.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * No permission at all.
         *
         * @since 1.0.0
         */
        public val NONE: FilePermissions = FilePermissions(0)

        /**
         * `rw-------`, a file only its owner may read and write.
         *
         * @since 1.0.0
         */
        public val OWNER_ONLY: FilePermissions = FilePermissions(0x180)

        /**
         * `rwx------`, a directory only its owner may enter and change.
         *
         * @since 1.0.0
         */
        public val OWNER_ONLY_DIRECTORY: FilePermissions = FilePermissions(0x1C0)

        /**
         * `rw-r--r--`, the usual permissions of a file.
         *
         * @since 1.0.0
         */
        public val DEFAULT_FILE: FilePermissions = FilePermissions(0x1A4)

        /**
         * `rwxr-xr-x`, the usual permissions of a directory.
         *
         * @since 1.0.0
         */
        public val DEFAULT_DIRECTORY: FilePermissions = FilePermissions(0x1ED)

        /**
         * Returns the permissions of [permissions].
         *
         * @param permissions the permissions to set.
         * @return the permissions.
         * @since 1.0.0
         */
        public fun of(permissions: Collection<FilePermission>): FilePermissions = NONE.with(permissions)

        /**
         * Returns the POSIX permissions of the mode [mode], such as `0x1A4` for `0644`.
         *
         * @param mode the mode, at most `0x1FF`.
         * @return the permissions.
         * @throws IllegalArgumentException if [mode] has bits beyond the nine POSIX bits.
         * @since 1.0.0
         */
        public fun posix(mode: Int): FilePermissions {
            require(mode and POSIX_MASK.inv() == 0) { "A POSIX mode must be at most 0777" }
            return FilePermissions(mode)
        }

        /**
         * Parses the symbolic form [symbolic], such as `rw-r--r--`, or returns `null` if it is none.
         *
         * @param symbolic nine characters, each the letter of its place or `-`.
         * @return the permissions, or `null`.
         * @since 1.0.0
         */
        public fun parse(symbolic: String): FilePermissions? {
            if (symbolic.length != FilePermission.POSIX.size) return null
            val pairs = FilePermission.POSIX.zip(symbolic.toList())
            val isValid = pairs.all { (permission, symbol) -> symbol == permission.symbol || symbol == NO_SYMBOL }
            val set = pairs.mapNotNull { (permission, symbol) -> permission.takeIf { symbol == permission.symbol } }
            return of(set).takeIf { isValid }
        }
    }
}
