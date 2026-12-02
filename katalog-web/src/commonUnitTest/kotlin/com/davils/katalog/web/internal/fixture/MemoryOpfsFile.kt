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
import com.davils.katalog.web.internal.OpfsChunk
import com.davils.katalog.web.internal.OpfsDirectory
import com.davils.katalog.web.internal.OpfsFile
import com.davils.katalog.web.internal.OpfsFileFacts
import com.davils.katalog.web.internal.OpfsWritable

internal class MemoryOpfsFile(private val opfs: MemoryOpfs, private val node: MemoryOpfsNode.File) : OpfsFile {
    override val name: String get() = node.name

    private val facts: OpfsFileFacts get() = OpfsFileFacts(
        size = node.content.size.toLong(),
        lastModified = node.lastModified,
    )

    override suspend fun facts(): BrowserResult<OpfsFileFacts> = opfs.locked {
        BrowserResult.Ok(facts).takeIf { node.isAttached } ?: MemoryOpfs.NOT_FOUND
    }

    override suspend fun read(offset: Long, length: Int): BrowserResult<OpfsChunk> = opfs.locked {
        val from = offset.coerceAtMost(node.content.size.toLong()).toInt()
        val until = minOf(a = from.toLong() + length, b = node.content.size.toLong()).toInt()
        val chunk = OpfsChunk(bytes = node.content.copyOfRange(fromIndex = from, toIndex = until), facts = facts)
        BrowserResult.Ok(chunk).takeIf { node.isAttached } ?: MemoryOpfs.NOT_FOUND
    }

    override suspend fun openWritable(keepExistingData: Boolean): BrowserResult<OpfsWritable> = opfs.locked {
        val staged = node.content.copyOf().takeIf { keepExistingData } ?: ByteArray(0)
        val refusal = BrowserResult.UNAVAILABLE.takeUnless { opfs.isWritableSupported }
            ?: MemoryOpfs.NOT_FOUND.takeUnless { node.isAttached }
        refusal ?: BrowserResult.Ok(MemoryOpfsWritable(opfs = opfs, node = node, staged = staged))
    }

    override suspend fun moveTo(target: OpfsDirectory, name: String): BrowserResult<Unit> =
        opfs.moved(node = node, target = target, name = name)
}
