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
 * A permission bit of POSIX, the counterpart of `java.nio.file.attribute.PosixFilePermission`.
 *
 * @property bit the bit of the permission in a POSIX mode, such as `0400` for [OwnerRead].
 * @since 2.0.0
 */
public enum class PosixPermission(public val bit: Int) {
    /**
     * The owner may read the file or list the directory.
     *
     * @since 2.0.0
     */
    OwnerRead(bit = 0x100),

    /**
     * The owner may write the file or change the entries of the directory.
     *
     * @since 2.0.0
     */
    OwnerWrite(bit = 0x80),

    /**
     * The owner may run the file or enter the directory.
     *
     * @since 2.0.0
     */
    OwnerExecute(bit = 0x40),

    /**
     * The group may read the file or list the directory.
     *
     * @since 2.0.0
     */
    GroupRead(bit = 0x20),

    /**
     * The group may write the file or change the entries of the directory.
     *
     * @since 2.0.0
     */
    GroupWrite(bit = 0x10),

    /**
     * The group may run the file or enter the directory.
     *
     * @since 2.0.0
     */
    GroupExecute(bit = 0x8),

    /**
     * Everyone else may read the file or list the directory.
     *
     * @since 2.0.0
     */
    OthersRead(bit = 0x4),

    /**
     * Everyone else may write the file or change the entries of the directory.
     *
     * @since 2.0.0
     */
    OthersWrite(bit = 0x2),

    /**
     * Everyone else may run the file or enter the directory.
     *
     * @since 2.0.0
     */
    OthersExecute(bit = 0x1),
    ;

    /**
     * Converts between sets of permissions and POSIX modes.
     *
     * @since 2.0.0
     */
    public companion object {
        /**
         * Read and write for the owner alone, the permissions of a file only its owner may see.
         *
         * @since 2.0.0
         */
        public val OWNER_ONLY_FILE: Set<PosixPermission> = setOf(OwnerRead, OwnerWrite)

        /**
         * Read, write and enter for the owner alone, the permissions of a private directory.
         *
         * @since 2.0.0
         */
        public val OWNER_ONLY_DIRECTORY: Set<PosixPermission> = setOf(OwnerRead, OwnerWrite, OwnerExecute)

        /**
         * Returns the permissions whose bits are set in [mode]; bits beyond the nine permissions are ignored.
         *
         * @param mode a POSIX mode, such as `0644`.
         * @return the permissions of the mode.
         * @since 2.0.0
         */
        public fun of(mode: Int): Set<PosixPermission> = entries.filterTo(LinkedHashSet()) { permission ->
            mode and permission.bit != 0
        }

        /**
         * Returns the POSIX mode of [permissions], such as `0644`.
         *
         * @param permissions the permissions to combine.
         * @return the mode with the bit of every permission set.
         * @since 2.0.0
         */
        public fun modeOf(permissions: Set<PosixPermission>): Int =
            permissions.fold(initial = 0) { mode, permission -> mode or permission.bit }
    }
}
