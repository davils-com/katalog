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

@file:OptIn(ExperimentalWasmJsInterop::class, DavilsInternal::class)

package com.davils.katalog.web.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlin.js.Promise

private const val ROOT_NAME: String = ""
private const val ESTIMATE: Int = 0
private const val PERSIST: Int = 1
private const val PERSISTED: Int = 2

@DavilsPlatformBinding
internal object BrowserOpfsBackend : OpfsBackend {
    override suspend fun root(): BrowserResult<OpfsDirectory> =
        settled(browserScope()?.let(::rootDirectory)).wrapped { handle -> BrowserDirectory(handle, ROOT_NAME) }

    override suspend fun estimate(): BrowserResult<StorageEstimate> = manage(ESTIMATE).wrapped { value ->
        StorageEstimate(usage = longOf(value, "usage"), quota = longOf(value, "quota"))
    }

    override suspend fun persist(): BrowserResult<Boolean> =
        manage(PERSIST).then { value -> BrowserResult.Ok(isTrue(value)) }

    override suspend fun isPersisted(): BrowserResult<Boolean> =
        manage(PERSISTED).then { value -> BrowserResult.Ok(isTrue(value)) }

    private suspend fun manage(action: Int): BrowserResult<JsAny?> =
        settled(browserScope()?.let { scope -> storageManagerCall(scope = scope, action = action) })
}

@JsFun(
    """(scope) => { try { const storage = scope.navigator ? scope.navigator.storage : undefined;
        return (storage && typeof storage.getDirectory === "function") ? storage.getDirectory() : null; }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun rootDirectory(scope: JsAny): Promise<JsAny?>?

@JsFun(
    """(scope, action) => { try { const storage = scope.navigator ? scope.navigator.storage : undefined;
        const name = ["estimate", "persist", "persisted"][action];
        return (storage && typeof storage[name] === "function") ? storage[name]() : null; }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun storageManagerCall(scope: JsAny, action: Int): Promise<JsAny?>?
