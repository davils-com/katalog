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

package com.davils.katalog.local.internal.host

internal sealed interface HostResult<out T> {
    data class Ok<out T>(val value: T) : HostResult<T>

    data class Failed(val failure: HostFailure) : HostResult<Nothing>
}

internal val done: HostResult<Unit> = HostResult.Ok(Unit)

internal fun HostFailure.failed(): HostResult.Failed = HostResult.Failed(this)

internal fun <T> HostResult<T>.valueOrNull(): T? = (this as? HostResult.Ok)?.value

internal fun HostResult<*>.failureOrNull(): HostFailure? = (this as? HostResult.Failed)?.failure

internal inline fun <T, R> HostResult<T>.then(next: (T) -> HostResult<R>): HostResult<R> = when (this) {
    is HostResult.Ok -> next(value)
    is HostResult.Failed -> this
}

internal inline fun <T, R> HostResult<T>.map(transform: (T) -> R): HostResult<R> = when (this) {
    is HostResult.Ok -> HostResult.Ok(transform(value))
    is HostResult.Failed -> this
}
