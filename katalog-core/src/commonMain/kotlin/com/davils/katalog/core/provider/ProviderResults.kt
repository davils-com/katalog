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
 * Returns the value of a success, or `null` for a failure.
 *
 * @param T the type of the value.
 * @return the value, or `null`.
 * @since 1.0.0
 */
public fun <T> ProviderResult<T>.getOrNull(): T? = when (this) {
    is ProviderResult.Success -> value
    is ProviderResult.Failure -> null
}

/**
 * Returns the failure, or `null` for a success.
 *
 * @return the failure, or `null`.
 * @since 1.0.0
 */
public fun ProviderResult<*>.failureOrNull(): FileFailure? = when (this) {
    is ProviderResult.Success -> null
    is ProviderResult.Failure -> failure
}

/**
 * Returns a success with the value [transform] gives, or the failure as it is.
 *
 * @param T the type of the value.
 * @param R the type of the transformed value.
 * @param transform transforms the value of a success.
 * @return the transformed result.
 * @since 1.0.0
 */
public inline fun <T, R> ProviderResult<T>.map(transform: (T) -> R): ProviderResult<R> = when (this) {
    is ProviderResult.Success -> ProviderResult.Success(transform(value))
    is ProviderResult.Failure -> this
}

/**
 * Returns the result [transform] gives for the value of a success, or the failure as it is.
 *
 * @param T the type of the value.
 * @param R the type of the value of the next result.
 * @param transform gives the next result.
 * @return the next result.
 * @since 1.0.0
 */
public inline fun <T, R> ProviderResult<T>.flatMap(transform: (T) -> ProviderResult<R>): ProviderResult<R> =
    when (this) {
        is ProviderResult.Success -> transform(value)
        is ProviderResult.Failure -> this
    }
