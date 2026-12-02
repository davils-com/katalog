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

internal class RangeReading(private val length: Int) {
    private val buffer: ByteArray = ByteArray(length)
    private var stamp: OpfsFileFacts? = null
    private var failure: BrowserFailure? = null
    private var isEnd: Boolean = false

    var filled: Int = 0
        private set

    val isOpen: Boolean get() = failure == null && !isEnd && filled < length

    fun take(chunk: BrowserResult<OpfsChunk>, wanted: Int) {
        when (chunk) {
            is BrowserResult.Failed -> failure = chunk.failure
            is BrowserResult.Ok -> accept(piece = chunk.value, wanted = wanted)
        }
    }

    fun result(): BrowserResult<ByteArray> =
        failure?.let { found -> BrowserResult.Failed(found) } ?: BrowserResult.Ok(buffer.copyOf(filled))

    private fun accept(piece: OpfsChunk, wanted: Int) {
        val known = stamp
        val isChanged = known != null && known != piece.facts
        val isOverlong = piece.isLongerThan(wanted)
        failure = BrowserFailure.Changed.takeIf { isChanged } ?: BrowserFailure.Failed.takeIf { isOverlong }
        if (failure != null) return
        stamp = piece.facts
        piece.bytes.copyInto(destination = buffer, destinationOffset = filled)
        filled += piece.bytes.size
        isEnd = piece.bytes.size < wanted
    }
}
