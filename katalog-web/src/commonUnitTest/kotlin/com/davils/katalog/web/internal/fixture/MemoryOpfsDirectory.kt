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
import com.davils.katalog.web.internal.OpfsDirectory
import com.davils.katalog.web.internal.OpfsEntry
import com.davils.katalog.web.internal.OpfsEntryKind
import com.davils.katalog.web.internal.OpfsFile
import com.davils.katalog.web.internal.OpfsListing
import com.davils.katalog.web.internal.OpfsNames
import com.davils.katalog.web.internal.then

internal class MemoryOpfsDirectory(private val opfs: MemoryOpfs, val node: MemoryOpfsNode.Directory) : OpfsDirectory {
    override val name: String get() = node.name

    override suspend fun directory(name: String, create: Boolean): BrowserResult<OpfsDirectory> = opfs.locked {
        childOf(name = name, create = create, isDirectory = true).then { child ->
            BrowserResult.Ok(MemoryOpfsDirectory(opfs, child as MemoryOpfsNode.Directory))
        }
    }

    override suspend fun file(name: String, create: Boolean): BrowserResult<OpfsFile> = opfs.locked {
        childOf(name = name, create = create, isDirectory = false).then { child ->
            BrowserResult.Ok(MemoryOpfsFile(opfs, child as MemoryOpfsNode.File))
        }
    }

    override suspend fun remove(name: String, recursive: Boolean): BrowserResult<Unit> = opfs.locked {
        val child = node.children[name]?.takeIf { node.isAttached }
        val directory = child as? MemoryOpfsNode.Directory
        val isFull = directory?.run { children.isNotEmpty() } == true && !recursive
        val refusal = MemoryOpfs.NOT_FOUND.takeIf { child == null } ?: MemoryOpfs.NOT_EMPTY.takeIf { isFull }
        refusal ?: BrowserResult.Ok(Unit).also { node.children.remove(name) }
    }

    override suspend fun entries(limit: Int): BrowserResult<OpfsListing> = opfs.locked {
        val all = node.children.map { (child, entry) -> OpfsEntry(child, kindOf(entry)) }
        val listing = OpfsListing(entries = all.take(limit), hasMore = all.size > limit, refused = 0)
        BrowserResult.Ok(listing).takeIf { node.isAttached } ?: MemoryOpfs.NOT_FOUND
    }

    override suspend fun moveTo(target: OpfsDirectory, name: String): BrowserResult<Unit> =
        opfs.moved(node = node, target = target, name = name)

    private fun childOf(name: String, create: Boolean, isDirectory: Boolean): BrowserResult<MemoryOpfsNode> {
        val refusal = MemoryOpfs.NOT_FOUND.takeUnless { node.isAttached }
            ?: MemoryOpfs.INVALID_NAME.takeUnless { OpfsNames.isValid(name) }
        return refusal ?: existingOrCreated(name = name, create = create, isDirectory = isDirectory)
    }

    private fun existingOrCreated(name: String, create: Boolean, isDirectory: Boolean): BrowserResult<MemoryOpfsNode> {
        val made = nodeOf(isDirectory).takeIf { create }
        val existing = node.children[name] ?: made?.also { child -> node.attach(name, child) }
        val isMatching = isDirectory == existing is MemoryOpfsNode.Directory
        return existing?.let { found -> BrowserResult.Ok(found).takeIf { isMatching } ?: MemoryOpfs.TYPE_MISMATCH }
            ?: MemoryOpfs.NOT_FOUND
    }

    private fun nodeOf(isDirectory: Boolean): MemoryOpfsNode = when (isDirectory) {
        true -> MemoryOpfsNode.Directory()
        false -> MemoryOpfsNode.File()
    }

    private fun kindOf(node: MemoryOpfsNode): OpfsEntryKind = when (node) {
        is MemoryOpfsNode.Directory -> OpfsEntryKind.Directory
        is MemoryOpfsNode.File -> OpfsEntryKind.File
    }
}
