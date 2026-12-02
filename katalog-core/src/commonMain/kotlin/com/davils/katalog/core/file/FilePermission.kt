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

/**
 * One permission of an entry: the nine POSIX bits and the read-only and hidden flags of Windows and the browser.
 *
 * @property bit the bit of the permission in [FilePermissions.bits].
 * @property symbol the letter of the permission in [FilePermissions.symbolic], `-` for the flags.
 * @since 1.0.0
 */
public enum class FilePermission(public val bit: Int, public val symbol: Char) {
    /**
     * The owner may read.
     *
     * @since 1.0.0
     */
    OwnerRead(bit = 0x100, symbol = 'r'),

    /**
     * The owner may write.
     *
     * @since 1.0.0
     */
    OwnerWrite(bit = 0x80, symbol = 'w'),

    /**
     * The owner may execute or enter.
     *
     * @since 1.0.0
     */
    OwnerExecute(bit = 0x40, symbol = 'x'),

    /**
     * The group may read.
     *
     * @since 1.0.0
     */
    GroupRead(bit = 0x20, symbol = 'r'),

    /**
     * The group may write.
     *
     * @since 1.0.0
     */
    GroupWrite(bit = 0x10, symbol = 'w'),

    /**
     * The group may execute or enter.
     *
     * @since 1.0.0
     */
    GroupExecute(bit = 0x8, symbol = 'x'),

    /**
     * Everyone else may read.
     *
     * @since 1.0.0
     */
    OthersRead(bit = 0x4, symbol = 'r'),

    /**
     * Everyone else may write.
     *
     * @since 1.0.0
     */
    OthersWrite(bit = 0x2, symbol = 'w'),

    /**
     * Everyone else may execute or enter.
     *
     * @since 1.0.0
     */
    OthersExecute(bit = 0x1, symbol = 'x'),

    /**
     * The entry is marked read-only, as Windows does.
     *
     * @since 1.0.0
     */
    ReadOnly(bit = 0x200, symbol = '-'),

    /**
     * The entry is marked hidden, as Windows does.
     *
     * @since 1.0.0
     */
    Hidden(bit = 0x400, symbol = '-'),
    ;

    /**
     * Lists the POSIX permissions.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The nine POSIX permissions in the order `rwxrwxrwx` writes them.
         *
         * @since 1.0.0
         */
        public val POSIX: List<FilePermission> = listOf(
            OwnerRead,
            OwnerWrite,
            OwnerExecute,
            GroupRead,
            GroupWrite,
            GroupExecute,
            OthersRead,
            OthersWrite,
            OthersExecute,
        )
    }
}
