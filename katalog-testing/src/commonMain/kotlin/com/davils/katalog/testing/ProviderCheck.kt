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

package com.davils.katalog.testing

/**
 * One check of a [ProviderContract]: a named, self-contained scenario against a fresh provider.
 *
 * A test framework runs [run] once per check, for example as one test per check named `"$group: $name"`. A check
 * creates its own provider through the fixture, closes it afterwards and throws [ContractViolation] if the provider
 * breaks the contract.
 *
 * @property group the capability or the concern the check belongs to, such as `writing` or `limits`.
 * @property name what the check verifies, as a sentence.
 * @property run runs the check.
 * @since 1.0.0
 */
public class ProviderCheck internal constructor(
    public val group: String,
    public val name: String,
    public val run: suspend () -> Unit,
) {
    private val facts: List<String> get() = listOf(group, name)

    /**
     * Tells whether [other] is a check of the same group and name.
     *
     * @param other the other value.
     * @return `true` if both checks have the same group and name.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is ProviderCheck && facts == other.facts

    /**
     * Returns a hash of the group and the name.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the group and the name of the check.
     *
     * @return the check.
     * @since 1.0.0
     */
    override fun toString(): String = "$group: $name"
}
