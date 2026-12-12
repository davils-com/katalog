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

internal enum class PosixPermission(val bit: Int) {
    OwnerRead(bit = 0x100),

    OwnerWrite(bit = 0x80),

    OwnerExecute(bit = 0x40),

    GroupRead(bit = 0x20),

    GroupWrite(bit = 0x10),

    GroupExecute(bit = 0x8),

    OthersRead(bit = 0x4),

    OthersWrite(bit = 0x2),

    OthersExecute(bit = 0x1),
    ;

    companion object {
        val OWNER_ONLY_FILE: Set<PosixPermission> = setOf(OwnerRead, OwnerWrite)

        val OWNER_ONLY_DIRECTORY: Set<PosixPermission> = setOf(OwnerRead, OwnerWrite, OwnerExecute)

        fun of(mode: Int): Set<PosixPermission> = entries.filterTo(LinkedHashSet()) { permission ->
            mode and permission.bit != 0
        }

        fun modeOf(permissions: Set<PosixPermission>): Int =
            permissions.fold(initial = 0) { mode, permission -> mode or permission.bit }
    }
}
