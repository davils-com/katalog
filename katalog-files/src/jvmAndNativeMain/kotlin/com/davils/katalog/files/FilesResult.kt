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
import com.davils.kore.core.text.SafeText

private const val NONE: String = "none"

/**
 * The outcome of an operation of [LocalFiles]: its value, or the [FileError] that stopped it.
 *
 * No exception crosses the API of [LocalFiles]; a cancellation of the calling coroutine is the only one that passes.
 *
 * @param T the type of the value.
 * @since 2.0.0
 */
public sealed interface FilesResult<out T> {
    /**
     * The operation succeeded.
     *
     * @param T the type of the value.
     * @property value what the operation returned.
     * @since 2.0.0
     */
    public class Success<out T> internal constructor(public val value: T) : FilesResult<T> {
        override fun equals(other: Any?): Boolean = other is Success<*> && value == other.value

        override fun hashCode(): Int = value.hashCode()

        override fun toString(): String = "Success(${value?.let { found -> found::class.simpleName }.orEmpty()})"
    }

    /**
     * The operation failed.
     *
     * @property error why it failed.
     * @property path the path the failure belongs to, or `null` when it belongs to no single path.
     * @property systemCode the error code of the operating system, such as `errno` or the result of `GetLastError`, or
     * `null` when none is known.
     * @since 2.0.0
     */
    public class Failure internal constructor(
        public val error: FileError,
        public val path: FilePath?,
        public val systemCode: Int?,
    ) : FilesResult<Nothing> {
        private val facts: List<Any?> get() = listOf(error, path, systemCode)

        override fun equals(other: Any?): Boolean = other is Failure && facts == other.facts

        override fun hashCode(): Int = facts.hashCode()

        override fun toString(): String {
            val shownPath = path?.let { found -> SafeText.quoted(found.toString()) } ?: NONE
            return "Failure($error, path=$shownPath, systemCode=${systemCode ?: NONE})"
        }
    }
}
