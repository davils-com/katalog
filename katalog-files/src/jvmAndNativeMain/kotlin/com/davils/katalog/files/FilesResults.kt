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
 * Returns the value of a [FilesResult.Success], or `null` for a failure.
 *
 * @param T the type of the value.
 * @return the value, or `null`.
 * @since 2.0.0
 */
public fun <T> FilesResult<T>.getOrNull(): T? = (this as? FilesResult.Success<T>)?.value

/**
 * Returns the error of a [FilesResult.Failure], or `null` for a success.
 *
 * @return the error, or `null`.
 * @since 2.0.0
 */
public fun FilesResult<*>.errorOrNull(): FileError? = (this as? FilesResult.Failure)?.error

/**
 * Returns the value of a [FilesResult.Success] or throws the failure as a [FilesException].
 *
 * @param T the type of the value.
 * @return the value.
 * @throws FilesException if the result is a failure.
 * @since 2.0.0
 */
public fun <T> FilesResult<T>.getOrThrow(): T = when (this) {
    is FilesResult.Success -> value
    is FilesResult.Failure -> throw FilesException(error = error, path = path, systemCode = systemCode)
}

/**
 * Returns the result of [transform] applied to the value of a success, or the failure unchanged.
 *
 * @param T the type of the value.
 * @param R the type of the transformed value.
 * @param transform turns the value into another.
 * @return the transformed result.
 * @since 2.0.0
 */
public inline fun <T, R> FilesResult<T>.map(transform: (T) -> R): FilesResult<R> = when (this) {
    is FilesResult.Success -> succeeded(transform(value))
    is FilesResult.Failure -> this
}

@PublishedApi
internal fun <T> succeeded(value: T): FilesResult<T> = FilesResult.Success(value)
