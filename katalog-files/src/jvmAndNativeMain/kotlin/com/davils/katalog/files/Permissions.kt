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
import com.davils.kore.core.collection.immutableSet

private const val OWNER_SHIFT: Int = 6
private const val GROUP_SHIFT: Int = 3
private const val OTHERS_SHIFT: Int = 0
private const val READ_BIT: Int = 4
private const val WRITE_BIT: Int = 2
private const val EXECUTE_BIT: Int = 1
private const val DENIED: Char = '-'
private val SHIFTS: List<Int> = listOf(OWNER_SHIFT, GROUP_SHIFT, OTHERS_SHIFT)
private val RIGHTS: List<Pair<Right, Int>> =
    listOf(Right.Read to READ_BIT, Right.Write to WRITE_BIT, Right.Execute to EXECUTE_BIT)
private val LETTERS: Map<Right, Char> = mapOf(Right.Read to 'r', Right.Write to 'w', Right.Execute to 'x')

/**
 * The POSIX permissions of an entry: what its owner, its group and everyone else may do, created by `permissions`,
 * such as `permissions("rw-r-----")`, `permissions(0x1A0)` or `permissions { owner(read, write); group(read) }`.
 *
 * Windows has no POSIX permissions; it reports none and refuses to set them, and `setReadOnly` covers what it offers.
 * It is immutable and safe to share between threads.
 *
 * @property mode the permissions as a POSIX mode, such as `0x1A0`, the octal `0640`.
 * @since 2.0.0
 */
public class Permissions internal constructor(public val mode: Int) {
    /**
     * What the owner may do.
     *
     * @since 2.0.0
     */
    public val owner: Set<Right> get() = rightsAt(OWNER_SHIFT)

    /**
     * What the group may do.
     *
     * @since 2.0.0
     */
    public val group: Set<Right> get() = rightsAt(GROUP_SHIFT)

    /**
     * What everyone else may do.
     *
     * @since 2.0.0
     */
    public val others: Set<Right> get() = rightsAt(OTHERS_SHIFT)

    internal val posix: Set<PosixPermission> get() = PosixPermission.of(mode)

    private fun rightsAt(shift: Int): Set<Right> {
        val granted = RIGHTS.filter { [_, bit] -> mode and (bit shl shift) != 0 }
        return granted.map { [right, _] -> right }.immutableSet()
    }

    override fun equals(other: Any?): Boolean = other is Permissions && mode == other.mode

    override fun hashCode(): Int = mode

    /**
     * Writes the permissions as `ls -l` does, such as `rw-r-----`.
     *
     * @return nine letters, `r`, `w`, `x` or `-` for the owner, the group and everyone else.
     * @since 2.0.0
     */
    override fun toString(): String = SHIFTS.joinToString(separator = "") { shift ->
        RIGHTS.joinToString(separator = "") { [right, bit] ->
            val letter = LETTERS.getValue(right).takeIf { mode and (bit shl shift) != 0 } ?: DENIED
            letter.toString()
        }
    }

    internal companion object {
        fun of(permissions: Set<PosixPermission>): Permissions = Permissions(PosixPermission.modeOf(permissions))

        fun parsed(text: String): Permissions? {
            val letters = SHIFTS.flatMap { shift ->
                RIGHTS.map { [right, bit] -> Triple(first = right, second = bit, third = shift) }
            }
            if (text.length != letters.size) return null
            val granted = letters.mapIndexed { index, [right, bit, shift] ->
                val character = text[index]
                val isGranted = character == LETTERS.getValue(right)
                val isValid = isGranted || character == DENIED
                (bit shl shift).takeIf { isGranted } ?: (-1).takeUnless { isValid } ?: 0
            }
            return Permissions(granted.sum()).takeIf { granted.none { bits -> bits < 0 } }
        }

        fun ofRights(owner: Set<Right>, group: Set<Right>, others: Set<Right>): Permissions {
            val sets = listOf(owner to OWNER_SHIFT, group to GROUP_SHIFT, others to OTHERS_SHIFT)
            val mode = sets.sumOf { [rights, shift] ->
                RIGHTS.filter { [right, _] -> right in rights }.sumOf { [_, bit] -> bit shl shift }
            }
            return Permissions(mode)
        }
    }
}
