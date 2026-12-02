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

private const val MAX_CROSSING_NAME_LENGTH: Int = 1_024

@DavilsPlatformBinding
internal class BrowserDirectory(val handle: JsAny, override val name: String) : OpfsDirectory {
    override suspend fun directory(name: String, create: Boolean): BrowserResult<OpfsDirectory> =
        settled(childDirectory(handle = handle, name = name, create = create)).wrapped { child ->
            BrowserDirectory(child, name)
        }

    override suspend fun file(name: String, create: Boolean): BrowserResult<OpfsFile> =
        settled(childFile(handle = handle, name = name, create = create)).wrapped { child -> BrowserFile(child, name) }

    override suspend fun remove(name: String, recursive: Boolean): BrowserResult<Unit> =
        settled(removeEntry(handle = handle, name = name, recursive = recursive)).then { BrowserResult.Ok(Unit) }

    override suspend fun entries(limit: Int): BrowserResult<OpfsListing> = settled(
        listEntries(handle = handle, limit = limit, maxNameLength = MAX_CROSSING_NAME_LENGTH),
    ).wrapped(::listingOf)

    override suspend fun moveTo(target: OpfsDirectory, name: String): BrowserResult<Unit> {
        val targetHandle = (target as? BrowserDirectory)?.handle ?: return BrowserResult.UNAVAILABLE
        return settled(moveEntry(handle = handle, target = targetHandle, name = name)).then { BrowserResult.Ok(Unit) }
    }

    private fun listingOf(listing: JsAny): OpfsListing {
        val size = listingSize(listing)
        val entries = (0..<size).mapNotNull { index ->
            OpfsEntryKind.of(listingKind(listing, index))?.let { kind -> OpfsEntry(listingName(listing, index), kind) }
        }
        return OpfsListing(
            entries = entries,
            hasMore = isTrue(listingMore(listing)),
            refused = listingRefused(listing) + size - entries.size,
        )
    }
}

@JsFun(
    """(handle, name, create) => { try { return handle.getDirectoryHandle(name, { create: create }); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun childDirectory(handle: JsAny, name: String, create: Boolean): Promise<JsAny?>?

@JsFun(
    """(handle, name, create) => { try { return handle.getFileHandle(name, { create: create }); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun childFile(handle: JsAny, name: String, create: Boolean): Promise<JsAny?>?

@JsFun(
    """(handle, name, recursive) => { try { return handle.removeEntry(name, { recursive: recursive }); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun removeEntry(handle: JsAny, name: String, recursive: Boolean): Promise<JsAny?>?

@JsFun(
    """(handle, limit, max) => { try { if (typeof handle.entries !== "function") return null;
        return (async () => { const names = []; const kinds = []; let more = false; let refused = 0;
        for await (const [name, child] of handle.entries()) { if (names.length + refused >= limit) { more = true; break; }
        if (typeof name !== "string" || name.length > max) { refused += 1; continue; }
        names.push(name); kinds.push(child && typeof child.kind === "string" ? child.kind : ""); }
        return { names: names, kinds: kinds, more: more, refused: refused }; })(); }
        catch (e) { return Promise.reject(e); } }""",
)
private external fun listEntries(handle: JsAny, limit: Int, maxNameLength: Int): Promise<JsAny?>?

@JsFun(
    """(handle, target, name) => { try { return typeof handle.move === "function" ? handle.move(target, name) : null; }
        catch (e) { return Promise.reject(e); } }""",
)
internal external fun moveEntry(handle: JsAny, target: JsAny, name: String): Promise<JsAny?>?

@JsFun("(listing) => listing.names.length")
private external fun listingSize(listing: JsAny): Int

@JsFun("(listing, index) => listing.names[index]")
private external fun listingName(listing: JsAny, index: Int): String

@JsFun("(listing, index) => listing.kinds[index]")
private external fun listingKind(listing: JsAny, index: Int): String?

@JsFun("(listing) => listing.more")
private external fun listingMore(listing: JsAny): JsAny?

@JsFun("(listing) => listing.refused")
private external fun listingRefused(listing: JsAny): Int
