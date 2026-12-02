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
internal class BrowserBroadcastPort(private val channel: JsAny) : BroadcastPort {
    override fun post(message: String): BrowserFailure? =
        postMessage(channel = channel, message = message)?.let(::browserFailureOf)

    override fun listen(maxLength: Int, listener: (String) -> Unit): Boolean =
        listenChannel(channel = channel, maxLength = maxLength, callback = listener)

    override fun close() {
        closeChannel(channel)
    }
}

@JsFun(
    """(channel, message) => { try { channel.postMessage(message); return null; } catch (e) {
        return (e !== null && typeof e === "object" && typeof e.name === "string") ? e.name.slice(0, 64)
        : "Error"; } }""",
)
private external fun postMessage(channel: JsAny, message: String): String?

@JsFun(
    """(channel, max, callback) => { try { channel.onmessage = (event) => { try { const data = event.data;
        if (typeof data === "string" && data.length <= max) callback(data); } catch (e) { } }; return true; }
        catch (e) { return false; } }""",
)
private external fun listenChannel(channel: JsAny, maxLength: Int, callback: (String) -> Unit): Boolean

@JsFun("(channel) => { try { channel.onmessage = null; channel.close(); } catch (e) { } }")
private external fun closeChannel(channel: JsAny)
