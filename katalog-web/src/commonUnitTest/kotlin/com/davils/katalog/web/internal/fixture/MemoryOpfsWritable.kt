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

import com.davils.katalog.web.internal.BrowserResult
import com.davils.katalog.web.internal.OpfsWritable

internal class MemoryOpfsWritable(
    private val opfs: MemoryOpfs,
    private val node: MemoryOpfsNode.File,
    private var staged: ByteArray,
) : OpfsWritable {
    private var cursor: Long = 0
    private var isFinished: Boolean = false

    override suspend fun write(bytes: ByteArray, position: Long?): BrowserResult<Unit> = opfs.locked {
        val at = (position ?: cursor).toInt()
        val grown = staged.copyOf(maxOf(a = staged.size, b = at + bytes.size))
        val usage = opfs.origin.bytes() - node.content.size + grown.size
        val refusal = MemoryOpfs.INVALID_STATE.takeIf { isFinished } ?: MemoryOpfs.QUOTA.takeIf { usage > opfs.quota }
        refusal ?: BrowserResult.Ok(Unit).also {
            bytes.copyInto(destination = grown, destinationOffset = at)
            staged = grown
            cursor = at.toLong() + bytes.size
        }
    }

    override suspend fun truncate(size: Long): BrowserResult<Unit> = opfs.locked {
        staged = staged.copyOf(size.toInt())
        BrowserResult.Ok(Unit)
    }

    override suspend fun close(): BrowserResult<Unit> = opfs.locked {
        MemoryOpfs.INVALID_STATE.takeIf { isFinished } ?: BrowserResult.Ok(Unit).also {
            isFinished = true
            node.content = staged
            node.lastModified = opfs.tick()
        }
    }

    override suspend fun abort(): BrowserResult<Unit> = opfs.locked {
        isFinished = true
        BrowserResult.Ok(Unit)
    }
}
