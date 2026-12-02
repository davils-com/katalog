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

import com.davils.katalog.web.WebLimits

internal object OpfsPaths {
    suspend fun directoryAt(root: OpfsDirectory, names: List<String>, create: Boolean): BrowserResult<OpfsDirectory> {
        val refusal = refusalOf(names)
        if (refusal != null) return refusal
        var current: BrowserResult<OpfsDirectory> = BrowserResult.Ok(root)
        var index = 0
        while (current is BrowserResult.Ok && index < names.size) {
            current = current.value.directory(name = names[index], create = create)
            index += 1
        }
        return current
    }

    suspend fun fileAt(root: OpfsDirectory, names: List<String>, create: Boolean): BrowserResult<OpfsFile> {
        val refusal = refusalOf(names) ?: BrowserResult.Failed(BrowserFailure.InvalidName).takeIf { names.isEmpty() }
        if (refusal != null) return refusal
        val parents = names.subList(fromIndex = 0, toIndex = names.size - 1)
        return directoryAt(root = root, names = parents, create = create).then { directory ->
            directory.file(name = names.last(), create = create)
        }
    }

    suspend fun listed(directory: OpfsDirectory): BrowserResult<OpfsListing> =
        directory.entries(WebLimits.MAX_DIRECTORY_ENTRIES).then { listing ->
            when (listing.hasMore) {
                true -> BrowserResult.Failed(BrowserFailure.TooLarge)
                false -> BrowserResult.Ok(checked(listing))
            }
        }

    private fun checked(listing: OpfsListing): OpfsListing {
        val (valid, invalid) = listing.entries.partition { entry -> OpfsNames.isValid(entry.name) }
        return OpfsListing(entries = valid, hasMore = false, refused = listing.refused + invalid.size)
    }

    private fun refusalOf(names: List<String>): BrowserResult.Failed? {
        val isRefused = names.size > WebLimits.MAX_DEPTH || !names.all(OpfsNames::isValid)
        return BrowserResult.Failed(BrowserFailure.InvalidName).takeIf { isRefused }
    }
}
