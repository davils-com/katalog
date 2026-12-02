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

package com.davils.katalog.web.internal.fixture

import com.davils.katalog.web.internal.BrowserFailure
import com.davils.katalog.web.internal.BrowserResult
import com.davils.katalog.web.internal.OpfsChunk
import com.davils.katalog.web.internal.OpfsDirectory
import com.davils.katalog.web.internal.OpfsFile
import com.davils.katalog.web.internal.OpfsFileFacts
import com.davils.katalog.web.internal.OpfsWritable

internal class FakeFile(override val name: String = "file") : OpfsFile {
    var content: ByteArray = ByteArray(0)
    var lastModified: Long = 1
    var factsFailure: BrowserFailure? = null
    var readFailure: BrowserFailure? = null
    var openFailure: BrowserFailure? = null
    var changeAtRead: Int = 0
    var overlongBy: Int = 0
    var shortBy: Int = 0
    var isThrowing: Boolean = false
    val reads: MutableList<Int> = mutableListOf()
    val writable: FakeWritable = FakeWritable(this)

    private val currentFacts: OpfsFileFacts get() = OpfsFileFacts(content.size.toLong(), lastModified)

    override suspend fun facts(): BrowserResult<OpfsFileFacts> =
        factsFailure?.let { failure -> BrowserResult.Failed(failure) } ?: BrowserResult.Ok(currentFacts)

    override suspend fun read(offset: Long, length: Int): BrowserResult<OpfsChunk> {
        reads += length
        check(!isThrowing) { "the read broke" }
        if (reads.size == changeAtRead) lastModified += 1
        val failure = readFailure
        if (failure != null) return BrowserResult.Failed(failure)
        val from = offset.toInt().coerceAtMost(content.size)
        val until = (from + length + overlongBy - shortBy).coerceAtMost(content.size)
        val bytes = content.copyOfRange(fromIndex = from, toIndex = until)
        return BrowserResult.Ok(OpfsChunk(bytes = bytes, facts = currentFacts))
    }

    override suspend fun openWritable(keepExistingData: Boolean): BrowserResult<OpfsWritable> {
        val failure = openFailure
        if (failure != null) return BrowserResult.Failed(failure)
        writable.begin(keepExistingData)
        return BrowserResult.Ok(writable)
    }

    override suspend fun moveTo(target: OpfsDirectory, name: String): BrowserResult<Unit> = BrowserResult.UNAVAILABLE
}
