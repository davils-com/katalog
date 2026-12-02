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

private const val AT_CURSOR: Double = -1.0
private const val CLOSE: Int = 0
private const val ABORT: Int = 1

@DavilsPlatformBinding
internal class BrowserWritable(private val stream: JsAny) : OpfsWritable {
    override suspend fun write(bytes: ByteArray, position: Long?): BrowserResult<Unit> {
        val text = Latin1.encoded(bytes = bytes, from = 0, until = bytes.size)
        val at = position?.toDouble() ?: AT_CURSOR
        return settled(writeChunk(stream = stream, text = text, position = at)).then { BrowserResult.Ok(Unit) }
    }

    override suspend fun truncate(size: Long): BrowserResult<Unit> =
        settled(truncateStream(stream = stream, size = size.toDouble())).then { BrowserResult.Ok(Unit) }

    override suspend fun close(): BrowserResult<Unit> = finish(CLOSE)

    override suspend fun abort(): BrowserResult<Unit> = finish(ABORT)

    private suspend fun finish(action: Int): BrowserResult<Unit> =
        settled(finishStream(stream = stream, action = action)).then { BrowserResult.Ok(Unit) }
}

@JsFun(
    """(stream, text, position) => { try { const bytes = new Uint8Array(text.length);
        for (let index = 0; index < text.length; index += 1) { bytes[index] = text.charCodeAt(index) & 255; }
        return stream.write(position < 0 ? bytes : { type: "write", position: position, data: bytes }); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun writeChunk(stream: JsAny, text: String, position: Double): Promise<JsAny?>?

@JsFun("(stream, size) => { try { return stream.truncate(size); } catch (e) { return Promise.reject(e); } }")
private external fun truncateStream(stream: JsAny, size: Double): Promise<JsAny?>?

@JsFun(
    """(stream, action) => { try { return action === 0 ? stream.close() : stream.abort(); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun finishStream(stream: JsAny, action: Int): Promise<JsAny?>?
