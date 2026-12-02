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

package com.davils.katalog.web.internal

internal sealed class BrowserResult<out T> {
    fun valueOrNull(): T? = (this as? Ok)?.value

    fun failureOrNull(): BrowserFailure? = (this as? Failed)?.failure

    internal data class Ok<out T>(val value: T) : BrowserResult<T>()

    internal data class Failed(val failure: BrowserFailure) : BrowserResult<Nothing>()

    internal companion object {
        val UNAVAILABLE: Failed = Failed(BrowserFailure.Unavailable)
    }
}

internal inline fun <T, R> BrowserResult<T>.then(next: (T) -> BrowserResult<R>): BrowserResult<R> = when (this) {
    is BrowserResult.Ok -> next(value)
    is BrowserResult.Failed -> this
}
