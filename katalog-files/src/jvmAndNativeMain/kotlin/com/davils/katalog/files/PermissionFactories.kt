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

private const val MAX_MODE: Int = 0x1FF

/**
 * Reads the permissions [text] as `ls -l` writes them, such as `rw-r-----`.
 *
 * @param text nine letters: `r`, `w` and `x` in their places or `-`, for the owner, the group and everyone else.
 * @return the permissions.
 * @throws IllegalArgumentException if the text is not nine such letters; the message never shows the text.
 * @since 2.0.0
 */
public fun permissions(text: String): Permissions =
    requireNotNull(Permissions.parsed(text)) { "Permissions are nine letters such as rw-r-----" }

/**
 * Returns the permissions of the POSIX [mode], such as `0x1A0` for the octal `0640`.
 *
 * @param mode the mode, its nine bits of permissions only.
 * @return the permissions.
 * @throws IllegalArgumentException if the mode sets a bit beyond the nine permissions.
 * @since 2.0.0
 */
public fun permissions(mode: Int): Permissions {
    require(mode in 0..MAX_MODE) { "A mode of permissions lies between 0 and 0777" }
    return Permissions(mode)
}

/**
 * Declares permissions right by right: `permissions { owner(read, write); group(read) }`.
 *
 * @param block grants the rights.
 * @return the permissions.
 * @since 2.0.0
 */
public fun permissions(block: PermissionsBuilder.() -> Unit): Permissions {
    val builder = PermissionsBuilder()
    builder.block()
    return builder.build()
}
