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

package com.davils.katalog.core.provider

import com.davils.katalog.core.file.FileFailure

/**
 * The outcome of a call to a [FileProvider]: its [Success] value or its [Failure].
 *
 * A provider reports every expected outcome as a value, such as [FileFailure.NotFound]; what it throws instead is
 * contained by the file system and reported as [FileFailure.Failed].
 *
 * @param T the type of the value of a success.
 * @since 1.0.0
 */
public sealed interface ProviderResult<out T> {
    /**
     * The call succeeded with [value].
     *
     * @param T the type of the value.
     * @property value what the call produced.
     * @since 1.0.0
     */
    public class Success<out T>(public val value: T) : ProviderResult<T> {
        private val facts: List<Any?> get() = listOf(value)

        override fun equals(other: Any?): Boolean = other is Success<*> && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns `Success` and the simple type name of the value, never the value itself.
         *
         * @return the result.
         * @since 1.0.0
         */
        override fun toString(): String = "Success(${value?.let { found -> found::class.simpleName }.orEmpty()})"
    }

    /**
     * The call failed with [failure].
     *
     * @property failure why it failed.
     * @since 1.0.0
     */
    public class Failure(public val failure: FileFailure) : ProviderResult<Nothing> {
        private val facts: List<Any> get() = listOf(failure)

        override fun equals(other: Any?): Boolean = other is Failure && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure.
         *
         * @return the result.
         * @since 1.0.0
         */
        override fun toString(): String = "Failure($failure)"
    }
}
