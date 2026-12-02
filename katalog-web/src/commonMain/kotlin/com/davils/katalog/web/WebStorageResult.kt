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

package com.davils.katalog.web

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * The outcome of an operation of a [WebStorage]: a [Success] with its value or a [Failure] with its reason.
 *
 * A [WebStorage] never throws for what the browser refuses; every refusal is a [Failure]. A result is immutable.
 *
 * @param T the type of the value of a success.
 * @since 1.0.0
 */
public sealed class WebStorageResult<out T> {
    /**
     * Returns the value of a [Success], or `null` for a [Failure].
     *
     * @return the value, or `null`.
     * @since 1.0.0
     */
    public fun valueOrNull(): T? = (this as? Success)?.value

    /**
     * Returns the reason of a [Failure], or `null` for a [Success].
     *
     * @return the reason, or `null`.
     * @since 1.0.0
     */
    public fun failureOrNull(): WebStorageFailure? = (this as? Failure)?.failure

    /**
     * An operation that succeeded.
     *
     * Its [toString] never shows the value, which may be a stored setting of the user.
     *
     * @param T the type of the value.
     * @property value what the operation returned.
     * @since 1.0.0
     */
    public class Success<out T> internal constructor(public val value: T) : WebStorageResult<T>() {
        override fun equals(other: Any?): Boolean = other is Success<*> && value == other.value

        override fun hashCode(): Int = value.hashCode()

        override fun toString(): String = "WebStorageResult.Success(value=${SafeText.REDACTED})"
    }

    /**
     * An operation that the area or the limits refused.
     *
     * @property failure why the operation did not succeed.
     * @since 1.0.0
     */
    public class Failure internal constructor(public val failure: WebStorageFailure) : WebStorageResult<Nothing>() {
        override fun equals(other: Any?): Boolean = other is Failure && failure == other.failure

        override fun hashCode(): Int = failure.hashCode()

        override fun toString(): String = "WebStorageResult.Failure(failure=$failure)"
    }
}
