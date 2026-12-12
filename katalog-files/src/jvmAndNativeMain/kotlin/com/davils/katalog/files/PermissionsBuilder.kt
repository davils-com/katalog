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

import com.davils.kore.core.annotation.DavilsDsl

/**
 * Declares [Permissions] right by right: `permissions { owner(read, write); group(read) }`.
 *
 * What is not granted is denied; granting a right twice changes nothing.
 *
 * @since 2.0.0
 */
@DavilsDsl
public class PermissionsBuilder internal constructor() {
    private val owner = LinkedHashSet<Right>()
    private val group = LinkedHashSet<Right>()
    private val others = LinkedHashSet<Right>()

    /**
     * The right to read, [Right.Read].
     *
     * @since 2.0.0
     */
    public val read: Right = Right.Read

    /**
     * The right to write, [Right.Write].
     *
     * @since 2.0.0
     */
    public val write: Right = Right.Write

    /**
     * The right to run or enter, [Right.Execute].
     *
     * @since 2.0.0
     */
    public val execute: Right = Right.Execute

    /**
     * Grants [rights] to the owner.
     *
     * @param rights the rights to grant.
     * @since 2.0.0
     */
    public fun owner(vararg rights: Right) {
        owner.addAll(rights)
    }

    /**
     * Grants [rights] to the group.
     *
     * @param rights the rights to grant.
     * @since 2.0.0
     */
    public fun group(vararg rights: Right) {
        group.addAll(rights)
    }

    /**
     * Grants [rights] to everyone else.
     *
     * @param rights the rights to grant.
     * @since 2.0.0
     */
    public fun others(vararg rights: Right) {
        others.addAll(rights)
    }

    internal fun build(): Permissions = Permissions.ofRights(owner = owner, group = group, others = others)
}
