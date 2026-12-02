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

package com.davils.katalog.core.file

import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * The outcome of an operation of a file system: its [Success] value or the [Failure] at a path.
 *
 * Expected failures, such as a missing file or a refused access, are values of this type and never exceptions; only
 * [getOrThrow] turns a failure into a [FileException].
 *
 * @param T the type of the value of a success.
 * @since 1.0.0
 */
public sealed interface FileResult<out T> {
    /**
     * The operation succeeded with [value].
     *
     * @param T the type of the value.
     * @property value what the operation produced.
     * @since 1.0.0
     */
    public class Success<out T>(public val value: T) : FileResult<T> {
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
     * The operation failed at [path] with [failure].
     *
     * @property path the path the failure happened at, which in a recursive operation may lie below the path it was
     * started at.
     * @property failure why it failed.
     * @since 1.0.0
     */
    public class Failure(public val path: Path, public val failure: FileFailure) : FileResult<Nothing> {
        private val facts: List<Any> get() = listOf(path, failure)

        override fun equals(other: Any?): Boolean = other is Failure && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        /**
         * Returns the failure with the path escaped and shortened by `SafeText`.
         *
         * @return the result.
         * @since 1.0.0
         */
        override fun toString(): String = "Failure(${SafeText.quoted(path.toString())}, $failure)"
    }
}
