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

import com.davils.katalog.web.WebStorageFailure

internal const val UNAVAILABLE_NAME: String = "katalog.unavailable"
internal const val BUSY_NAME: String = "katalog.busy"
private const val QUOTA_EXCEEDED: String = "QuotaExceededError"

private val failuresByName: Map<String, BrowserFailure> = mapOf(
    "NotFoundError" to BrowserFailure.NotFound,
    "TypeMismatchError" to BrowserFailure.TypeMismatch,
    "TypeError" to BrowserFailure.InvalidName,
    QUOTA_EXCEEDED to BrowserFailure.QuotaExceeded,
    "NS_ERROR_DOM_QUOTA_REACHED" to BrowserFailure.QuotaExceeded,
    "NoModificationAllowedError" to BrowserFailure.NoModificationAllowed,
    "InvalidModificationError" to BrowserFailure.InvalidModification,
    "InvalidStateError" to BrowserFailure.InvalidState,
    "NotAllowedError" to BrowserFailure.NotAllowed,
    "SecurityError" to BrowserFailure.Security,
    "AbortError" to BrowserFailure.Aborted,
    "NotSupportedError" to BrowserFailure.Unavailable,
    UNAVAILABLE_NAME to BrowserFailure.Unavailable,
    BUSY_NAME to BrowserFailure.Busy,
)

private val storageFailures: Map<BrowserFailure, WebStorageFailure> = mapOf(
    BrowserFailure.Unavailable to WebStorageFailure.Unavailable,
    BrowserFailure.QuotaExceeded to WebStorageFailure.QuotaExceeded,
)

internal fun browserFailureOf(name: String?): BrowserFailure = name?.let(failuresByName::get) ?: BrowserFailure.Failed

internal fun storageFailureOf(failure: BrowserFailure): WebStorageFailure =
    storageFailures[failure] ?: WebStorageFailure.Refused
