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

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.davils.katalog.web.internal

import kotlinx.coroutines.await
import kotlin.js.Promise

internal suspend fun settled(promise: Promise<JsAny?>?): BrowserResult<JsAny?> {
    val envelope = promise?.let(::settle)?.await() ?: return BrowserResult.UNAVAILABLE
    val failure = envelopeError(envelope)?.let(::browserFailureOf)
    return failure?.let { found -> BrowserResult.Failed(found) } ?: BrowserResult.Ok(envelopeValue(envelope))
}

internal inline fun <T> BrowserResult<JsAny?>.wrapped(wrap: (JsAny) -> T): BrowserResult<T> = then { value ->
    value?.let { found -> BrowserResult.Ok(wrap(found)) } ?: BrowserResult.Failed(BrowserFailure.Failed)
}

internal fun longOf(value: JsAny, name: String): Long {
    val number = numberOf(value, name)
    return number.coerceAtLeast(0.0).toLong()
}

@JsFun(
    """() => { try { const isWindow = typeof window === "object" && window !== null && typeof document === "object" &&
        document !== null; const isWorker = typeof WorkerGlobalScope === "function" &&
        globalThis instanceof WorkerGlobalScope; return (isWindow || isWorker) ? globalThis : null; }
        catch (e) { return null; } }""",
)
internal external fun browserScope(): JsAny?

@JsFun(
    """(p) => Promise.resolve(p).then((v) => ({ v: v === undefined ? null : v, e: null }), (e) => ({ v: null,
        e: (e !== null && typeof e === "object" && typeof e.name === "string") ? e.name.slice(0, 64) : "Error" }))""",
)
private external fun settle(promise: Promise<JsAny?>): Promise<JsAny?>

@JsFun("(envelope) => typeof envelope.e === \"string\" ? envelope.e : null")
private external fun envelopeError(envelope: JsAny): String?

@JsFun("(envelope) => envelope.v")
private external fun envelopeValue(envelope: JsAny): JsAny?

@JsFun(
    """(value, name) => { try { const number = value[name]; return (typeof number === "number" &&
        Number.isFinite(number)) ? number : -1; } catch (e) { return -1; } }""",
)
private external fun numberOf(value: JsAny, name: String): Double

@JsFun("(value) => value === true")
internal external fun isTrue(value: JsAny?): Boolean
