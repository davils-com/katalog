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
 * Runs [block] and returns its value as a [FileResult.Success], or the [FileException] it throws as a
 * [FileResult.Failure]: `attempt { file.readText() }`.
 *
 * Only a [FileException] is caught; a cancellation and every other exception pass through. The block may suspend when
 * the caller does.
 *
 * @param T the type of the value.
 * @param block the operations to run.
 * @return the result.
 * @since 2.0.0
 */
public inline fun <T> attempt(block: () -> T): FileResult<T> = try {
    succeeded(block())
} catch (failure: FileException) {
    failed(failure)
}

/**
 * Runs [action] with the value of a success and returns this result unchanged.
 *
 * @param T the type of the value.
 * @param action what runs with the value.
 * @return this result.
 * @since 2.0.0
 */
public inline fun <T> FileResult<T>.onSuccess(action: (T) -> Unit): FileResult<T> {
    if (this is FileResult.Success) action(value)
    return this
}

/**
 * Runs [action] with the exception of a failure and returns this result unchanged.
 *
 * @param T the type of the value.
 * @param action what runs with the exception.
 * @return this result.
 * @since 2.0.0
 */
public inline fun <T> FileResult<T>.onFailure(action: (FileException) -> Unit): FileResult<T> {
    if (this is FileResult.Failure) action(exception)
    return this
}

/**
 * Returns the value of a success, or `null` for a failure.
 *
 * @param T the type of the value.
 * @return the value, or `null`.
 * @since 2.0.0
 */
public fun <T> FileResult<T>.getOrNull(): T? = (this as? FileResult.Success<T>)?.value

/**
 * Returns the value of a success, or what [fallback] makes of the exception of a failure.
 *
 * @param T the type of the value.
 * @param fallback makes a value of the exception.
 * @return the value or the fallback.
 * @since 2.0.0
 */
public inline fun <T> FileResult<T>.getOrElse(fallback: (FileException) -> T): T = when (this) {
    is FileResult.Success -> value
    is FileResult.Failure -> fallback(exception)
}

/**
 * Returns the value of a success, or throws the exception of a failure.
 *
 * @param T the type of the value.
 * @return the value.
 * @throws FileException if the result is a failure.
 * @since 2.0.0
 */
public fun <T> FileResult<T>.getOrThrow(): T = getOrElse { failure -> throw failure }

/**
 * Returns the exception of a failure, or `null` for a success.
 *
 * @return the exception, or `null`.
 * @since 2.0.0
 */
public fun FileResult<*>.exceptionOrNull(): FileException? = (this as? FileResult.Failure)?.exception

@PublishedApi
internal fun <T> succeeded(value: T): FileResult<T> = FileResult.Success(value)

@PublishedApi
internal fun failed(exception: FileException): FileResult<Nothing> = FileResult.Failure(exception)
