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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileException
import com.davils.katalog.files.FileOperation
import com.davils.katalog.files.FilePath

internal sealed interface Raw<out T> {
    class Ok<out T>(val value: T) : Raw<T>

    class Failed(val error: FileError, val code: Int? = null) : Raw<Nothing>
}

internal val done: Raw<Unit> = Raw.Ok(Unit)

internal fun FileError.failed(code: Int? = null): Raw.Failed = Raw.Failed(this, code)

internal fun <T> Raw<T>.valueOrNull(): T? = (this as? Raw.Ok)?.value

internal fun Raw<*>.errorOrNull(): FileError? = (this as? Raw.Failed)?.error

internal fun Raw<*>.failure(): Raw.Failed = this as? Raw.Failed ?: FileError.Failed.failed()

internal inline fun <T, R> Raw<T>.then(next: (T) -> Raw<R>): Raw<R> = when (this) {
    is Raw.Ok -> next(value)
    is Raw.Failed -> this
}

internal inline fun <T, R> Raw<T>.map(transform: (T) -> R): Raw<R> = when (this) {
    is Raw.Ok -> Raw.Ok(transform(value))
    is Raw.Failed -> this
}

internal inline fun <T> Raw<T>.recover(error: FileError, fallback: () -> Raw<T>): Raw<T> {
    if (this is Raw.Failed && this.error == error) return fallback()
    return this
}

private val vanished: Set<FileError> = setOf(FileError.NotFound, FileError.NotDirectory)

internal val Raw<*>.isVanished: Boolean get() = errorOrNull() in vanished

internal inline fun <T> Raw<T>.recoverVanished(fallback: () -> Raw<T>): Raw<T> {
    if (isVanished) return fallback()
    return this
}

internal fun <T> Raw<T>.orNullIfMissing(): Raw<T?> = when (this) {
    is Raw.Ok -> this
    is Raw.Failed -> Raw.Ok(null).takeIf { error == FileError.NotFound } ?: this
}

internal fun <T> Raw<T>.orThrow(path: FilePath?, operation: FileOperation): T = when (this) {
    is Raw.Ok -> value
    is Raw.Failed -> throw FileException(error = error, path = path, operation = operation, systemCode = code)
}
