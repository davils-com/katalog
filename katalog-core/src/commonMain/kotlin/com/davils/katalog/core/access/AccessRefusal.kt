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
 * Why a file system refused an operation before it reached a provider.
 *
 * @since 1.0.0
 */
public sealed interface AccessRefusal {
    /**
     * The operation changes the file system, and the mount is read-only.
     *
     * @since 1.0.0
     */
    public object ReadOnlyMount : AccessRefusal {
        /**
         * Returns `ReadOnlyMount`.
         *
         * @return the refusal.
         * @since 1.0.0
         */
        override fun toString(): String = "ReadOnlyMount"
    }

    /**
     * A rule denies the operation.
     *
     * @property pattern the pattern of the rule.
     * @property subject whom the rule applies to.
     * @since 1.0.0
     */
    public class DeniedByRule internal constructor(
        public val pattern: String,
        public val subject: AccessSubject,
    ) : AccessRefusal {
        private val facts: List<Any> get() = listOf(pattern, subject)

        override fun equals(other: Any?): Boolean = other is DeniedByRule && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the refusal with the pattern escaped and shortened by `SafeText`.
         *
         * @return the refusal.
         * @since 1.0.0
         */
        override fun toString(): String = "DeniedByRule(${SafeText.quoted(pattern)}, $subject)"
    }

    /**
     * No rule allows the operation, and the access declaration denies what no rule allows.
     *
     * @since 1.0.0
     */
    public object NoMatchingAllow : AccessRefusal {
        /**
         * Returns `NoMatchingAllow`.
         *
         * @return the refusal.
         * @since 1.0.0
         */
        override fun toString(): String = "NoMatchingAllow"
    }

    /**
     * The path names an entry whose name is reserved for the file system and its providers, such as a file a write
     * stages; see `ReservedNames`.
     *
     * @since 1.0.0
     */
    public object ReservedName : AccessRefusal {
        /**
         * Returns `ReservedName`.
         *
         * @return the refusal.
         * @since 1.0.0
         */
        override fun toString(): String = "ReservedName"
    }
}
