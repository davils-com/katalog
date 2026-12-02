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
import com.davils.katalog.web.internal.OpfsWritable

internal class FakeWritable(private val file: FakeFile) : OpfsWritable {
    val pieces: MutableList<Int> = mutableListOf()
    var writeFailure: BrowserFailure? = null
    var closeFailure: BrowserFailure? = null
    var isClosed: Boolean = false
    var isAborted: Boolean = false
    private var staged: ByteArray = ByteArray(0)

    fun begin(keepExistingData: Boolean) {
        staged = file.content.takeIf { keepExistingData } ?: ByteArray(0)
    }

    override suspend fun write(bytes: ByteArray, position: Long?): BrowserResult<Unit> {
        pieces += bytes.size
        val failure = writeFailure
        if (failure != null) return BrowserResult.Failed(failure)
        staged += bytes
        return BrowserResult.Ok(Unit)
    }

    override suspend fun truncate(size: Long): BrowserResult<Unit> {
        staged = staged.copyOf(size.toInt())
        return BrowserResult.Ok(Unit)
    }

    override suspend fun close(): BrowserResult<Unit> {
        val failure = closeFailure
        if (failure != null) return BrowserResult.Failed(failure)
        file.content = staged
        isClosed = true
        return BrowserResult.Ok(Unit)
    }

    override suspend fun abort(): BrowserResult<Unit> {
        isAborted = true
        return BrowserResult.Ok(Unit)
    }
}
