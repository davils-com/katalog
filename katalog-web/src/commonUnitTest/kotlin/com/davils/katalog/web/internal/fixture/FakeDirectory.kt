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
import com.davils.katalog.web.internal.OpfsDirectory
import com.davils.katalog.web.internal.OpfsEntry
import com.davils.katalog.web.internal.OpfsEntryKind
import com.davils.katalog.web.internal.OpfsFile
import com.davils.katalog.web.internal.OpfsListing

internal class FakeDirectory(override val name: String = "") : OpfsDirectory {
    val directories: MutableMap<String, FakeDirectory> = linkedMapOf()
    val files: MutableMap<String, FakeFile> = linkedMapOf()
    var listing: OpfsListing? = null
    var lookups: Int = 0

    override suspend fun directory(name: String, create: Boolean): BrowserResult<OpfsDirectory> {
        lookups += 1
        val made = FakeDirectory(name).takeIf { create }
        val found = directories[name] ?: made?.also { directory -> directories[name] = directory }
        return found?.let { directory -> BrowserResult.Ok(directory) } ?: NOT_FOUND
    }

    override suspend fun file(name: String, create: Boolean): BrowserResult<OpfsFile> {
        lookups += 1
        val made = FakeFile(name).takeIf { create }
        val found = files[name] ?: made?.also { file -> files[name] = file }
        return found?.let { file -> BrowserResult.Ok(file) } ?: NOT_FOUND
    }

    override suspend fun remove(name: String, recursive: Boolean): BrowserResult<Unit> {
        val removed: Any? = directories.remove(name) ?: files.remove(name)
        return removed?.let { BrowserResult.Ok(Unit) } ?: NOT_FOUND
    }

    override suspend fun entries(limit: Int): BrowserResult<OpfsListing> {
        val children = directories.keys.map { child -> OpfsEntry(child, OpfsEntryKind.Directory) } +
            files.keys.map { child -> OpfsEntry(child, OpfsEntryKind.File) }
        return BrowserResult.Ok(listing ?: OpfsListing(entries = children, hasMore = false, refused = 0))
    }

    override suspend fun moveTo(target: OpfsDirectory, name: String): BrowserResult<Unit> = BrowserResult.UNAVAILABLE

    private companion object {
        val NOT_FOUND: BrowserResult.Failed = BrowserResult.Failed(BrowserFailure.NotFound)
    }
}
