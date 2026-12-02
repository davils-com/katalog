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
import kotlinx.coroutines.CancellationException
import kotlin.js.Promise

@DavilsPlatformBinding
internal object BrowserLockBackend : LockBackend {
    override suspend fun acquire(name: String, mode: LockMode, wait: Boolean): BrowserResult<HeldLock> {
        val isExclusive = mode == LockMode.Exclusive
        val request = browserScope()?.let { scope ->
            requestLock(scope = scope, name = name, exclusive = isExclusive, ifAvailable = !wait)
        } ?: return BrowserResult.UNAVAILABLE
        val granted = try {
            settled(lockGranted(request))
        } catch (cancelled: CancellationException) {
            abortLock(request)
            throw cancelled
        }
        return granted.then { BrowserResult.Ok(HeldLock { releaseLock(request) }) }
    }
}

@JsFun(
    """(scope, name, exclusive, ifAvailable) => { try { const locks = scope.navigator ? scope.navigator.locks
        : undefined; if (!locks || typeof locks.request !== "function") return null; let release = () => { };
        const held = new Promise((resolve) => { release = resolve; });
        const controller = (!ifAvailable && typeof AbortController === "function") ? new AbortController() : null;
        const options = { mode: exclusive ? "exclusive" : "shared" };
        if (ifAvailable) { options.ifAvailable = true; } else if (controller !== null) {
        options.signal = controller.signal; }
        const granted = new Promise((resolve, reject) => { locks.request(name, options, (lock) => {
        if (lock === null) { reject({ name: "katalog.busy" }); return undefined; } resolve(true); return held; })
        .catch(reject); });
        return { granted: granted, release: () => release(), abort: () => { if (controller !== null) {
        controller.abort(); } release(); } }; } catch (e) { return null; } }""",
)
private external fun requestLock(scope: JsAny, name: String, exclusive: Boolean, ifAvailable: Boolean): JsAny?

@JsFun("(request) => request.granted")
private external fun lockGranted(request: JsAny): Promise<JsAny?>

@JsFun("(request) => { try { request.release(); } catch (e) { } }")
private external fun releaseLock(request: JsAny)

@JsFun("(request) => { try { request.abort(); } catch (e) { } }")
private external fun abortLock(request: JsAny)
