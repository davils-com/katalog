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

/**
 * The outcome of a block run by [attempt]: its value, or the [FileException] that stopped it.
 *
 * @param T the type of the value.
 * @since 2.0.0
 */
public sealed interface FileResult<out T> {
    /**
     * The block returned.
     *
     * @param T the type of the value.
     * @property value what the block returned.
     * @since 2.0.0
     */
    public class Success<out T> internal constructor(public val value: T) : FileResult<T> {
        override fun equals(other: Any?): Boolean = other is Success<*> && value == other.value

        override fun hashCode(): Int = value.hashCode()

        override fun toString(): String = "Success(${value?.let { found -> found::class.simpleName }.orEmpty()})"
    }

    /**
     * The block failed.
     *
     * @property exception why it failed.
     * @since 2.0.0
     */
    public class Failure internal constructor(public val exception: FileException) : FileResult<Nothing> {
        override fun equals(other: Any?): Boolean = other is Failure && exception == other.exception

        override fun hashCode(): Int = exception.hashCode()

        override fun toString(): String = "Failure(${exception.error}, ${exception.operation})"
    }
}
