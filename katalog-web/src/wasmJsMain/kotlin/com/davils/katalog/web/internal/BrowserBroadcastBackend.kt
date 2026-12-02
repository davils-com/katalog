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

@DavilsPlatformBinding
internal object BrowserBroadcastBackend : BroadcastBackend {
    override fun open(name: String): BrowserResult<BroadcastPort> {
        val channel = browserScope()?.let { scope -> openChannel(scope = scope, name = name) }
        return channel?.let { found -> BrowserResult.Ok(BrowserBroadcastPort(found)) } ?: BrowserResult.UNAVAILABLE
    }
}

@JsFun(
    """(scope, name) => { try { return typeof scope.BroadcastChannel === "function"
        ? new scope.BroadcastChannel(name) : null; } catch (e) { return null; } }""",
)
private external fun openChannel(scope: JsAny, name: String): JsAny?
