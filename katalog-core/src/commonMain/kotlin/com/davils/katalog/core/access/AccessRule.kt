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

package com.davils.katalog.core.access

import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.path.Glob
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableSet

/**
 * One rule of a [FileAccess]: it allows or denies [operations] on the paths [pattern] matches for [subject].
 *
 * @property pattern the paths the rule applies to, matched against the names of a path below the root of its mount.
 * @param operations the operations the rule applies to.
 * @property effect whether the rule allows or denies.
 * @property subject whom the rule applies to.
 * @since 1.0.0
 */
public class AccessRule internal constructor(
    public val pattern: Glob,
    operations: Set<FileOperation>,
    public val effect: AccessEffect,
    public val subject: AccessSubject,
) {
    /**
     * The operations the rule applies to.
     *
     * @since 1.0.0
     */
    public val operations: Set<FileOperation> = operations.immutableSet()

    private val facts: List<Any> get() = listOf(pattern, operations, effect, subject)

    override fun equals(other: Any?): Boolean = other is AccessRule && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the rule with its pattern escaped and shortened by `SafeText`.
     *
     * @return the rule.
     * @since 1.0.0
     */
    override fun toString(): String =
        "AccessRule($effect $pattern for $subject, operations=${operations.sortedBy { operation ->
            operation.ordinal
        }})"
}
