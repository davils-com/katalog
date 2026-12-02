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

private const val SIZE: String = "size"
private const val MODIFIED: String = "lastModified"

@DavilsPlatformBinding
internal class BrowserFile(private val handle: JsAny, override val name: String) : OpfsFile {
    override suspend fun facts(): BrowserResult<OpfsFileFacts> = settled(snapshot(handle)).wrapped(::factsOf)

    override suspend fun read(offset: Long, length: Int): BrowserResult<OpfsChunk> {
        val slice = readSlice(handle = handle, offset = offset.toDouble(), end = (offset + length).toDouble())
        return settled(slice).then { value -> value?.let(::chunkOf) ?: BrowserResult.Failed(BrowserFailure.Failed) }
    }

    override suspend fun openWritable(keepExistingData: Boolean): BrowserResult<OpfsWritable> =
        settled(createWritable(handle = handle, keepExistingData = keepExistingData)).wrapped(::BrowserWritable)

    override suspend fun moveTo(target: OpfsDirectory, name: String): BrowserResult<Unit> {
        val targetHandle = (target as? BrowserDirectory)?.handle ?: return BrowserResult.UNAVAILABLE
        return settled(moveEntry(handle = handle, target = targetHandle, name = name)).then { BrowserResult.Ok(Unit) }
    }

    private fun chunkOf(value: JsAny): BrowserResult<OpfsChunk> {
        val bytes = Latin1.decoded(chunkText(value)) ?: return BrowserResult.Failed(BrowserFailure.Failed)
        return BrowserResult.Ok(OpfsChunk(bytes = bytes, facts = factsOf(value)))
    }

    private fun factsOf(value: JsAny): OpfsFileFacts =
        OpfsFileFacts(size = longOf(value, SIZE), lastModified = longOf(value, MODIFIED))
}

@JsFun("(handle) => { try { return handle.getFile(); } catch (e) { return Promise.reject(e); } }")
private external fun snapshot(handle: JsAny): Promise<JsAny?>?

@JsFun(
    """(handle, offset, end) => { try { return handle.getFile().then((file) => file.slice(offset, end).arrayBuffer()
        .then((buffer) => { const bytes = new Uint8Array(buffer); let text = "";
        for (let index = 0; index < bytes.length; index += 4096) {
        text += String.fromCharCode.apply(null, bytes.subarray(index, index + 4096)); }
        return { text: text, size: file.size, lastModified: file.lastModified }; })); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun readSlice(handle: JsAny, offset: Double, end: Double): Promise<JsAny?>?

@JsFun("""(chunk) => typeof chunk.text === "string" ? chunk.text : "" """)
private external fun chunkText(chunk: JsAny): String

@JsFun(
    """(handle, keep) => { try { return typeof handle.createWritable === "function"
        ? handle.createWritable({ keepExistingData: keep }) : null; } catch (e) { return Promise.reject(e); } }""",
)
private external fun createWritable(handle: JsAny, keepExistingData: Boolean): Promise<JsAny?>?
