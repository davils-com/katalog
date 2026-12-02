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

package com.davils.katalog.core.file

/**
 * Whether the result is a [FileResult.Success].
 *
 * @since 1.0.0
 */
public val FileResult<*>.isSuccess: Boolean get() = this is FileResult.Success

/**
 * Returns the value of a success, or `null` for a failure.
 *
 * @param T the type of the value.
 * @return the value, or `null`.
 * @since 1.0.0
 */
public fun <T> FileResult<T>.getOrNull(): T? = when (this) {
    is FileResult.Success -> value
    is FileResult.Failure -> null
}

/**
 * Returns the failure, or `null` for a success.
 *
 * @return the failure, or `null`.
 * @since 1.0.0
 */
public fun FileResult<*>.failureOrNull(): FileResult.Failure? = this as? FileResult.Failure

/**
 * Returns the value of a success, or throws a [FileException] for a failure.
 *
 * @param T the type of the value.
 * @return the value.
 * @throws FileException for a failure; its message shows the path escaped and the failure.
 * @since 1.0.0
 */
public fun <T> FileResult<T>.getOrThrow(): T = when (this) {
    is FileResult.Success -> value
    is FileResult.Failure -> throw FileException(path, failure)
}

/**
 * Returns the value of a success, or what [default] gives for a failure.
 *
 * @param T the type of the value.
 * @param default gives the value for a failure.
 * @return the value.
 * @since 1.0.0
 */
public inline fun <T> FileResult<T>.getOrElse(default: (FileResult.Failure) -> T): T = when (this) {
    is FileResult.Success -> value
    is FileResult.Failure -> default(this)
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
public inline fun <T, R> FileResult<T>.map(transform: (T) -> R): FileResult<R> = when (this) {
    is FileResult.Success -> FileResult.Success(transform(value))
    is FileResult.Failure -> this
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
public inline fun <T, R> FileResult<T>.flatMap(transform: (T) -> FileResult<R>): FileResult<R> = when (this) {
    is FileResult.Success -> transform(value)
    is FileResult.Failure -> this
}

/**
 * Returns what [onSuccess] gives for a success or what [onFailure] gives for a failure.
 *
 * @param T the type of the value.
 * @param R the type of the outcome.
 * @param onSuccess handles the value of a success.
 * @param onFailure handles a failure.
 * @return the outcome.
 * @since 1.0.0
 */
public inline fun <T, R> FileResult<T>.fold(onSuccess: (T) -> R, onFailure: (FileResult.Failure) -> R): R =
    when (this) {
        is FileResult.Success -> onSuccess(value)
        is FileResult.Failure -> onFailure(this)
    }

/**
 * Calls [block] with the value of a success and returns the result as it is.
 *
 * @param T the type of the value.
 * @param block handles the value.
 * @return this result.
 * @since 1.0.0
 */
public inline fun <T> FileResult<T>.onSuccess(block: (T) -> Unit): FileResult<T> {
    if (this is FileResult.Success) block(value)
    return this
}

/**
 * Calls [block] with a failure and returns the result as it is.
 *
 * @param T the type of the value.
 * @param block handles the failure.
 * @return this result.
 * @since 1.0.0
 */
public inline fun <T> FileResult<T>.onFailure(block: (FileResult.Failure) -> Unit): FileResult<T> {
    if (this is FileResult.Failure) block(this)
    return this
}
