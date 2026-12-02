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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * Whom an access rule applies to.
 *
 * @since 1.0.0
 */
public sealed interface AccessSubject {
    /**
     * Every caller, with or without a principal.
     *
     * @since 1.0.0
     */
    public object Anyone : AccessSubject {
        /**
         * Returns `Anyone`.
         *
         * @return the name of the subject.
         * @since 1.0.0
         */
        override fun toString(): String = "Anyone"
    }

    /**
     * Callers whose principal of Kore, as `currentPrincipal()` gives it, has the role [name].
     *
     * @property name the role.
     * @since 1.0.0
     */
    public class Role internal constructor(public val name: String) : AccessSubject {
        private val facts: List<Any> get() = listOf(name)

        override fun equals(other: Any?): Boolean = other is Role && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the role escaped and shortened by `SafeText`.
         *
         * @return the subject.
         * @since 1.0.0
         */
        override fun toString(): String = "Role(${SafeText.quoted(name)})"
    }
}
