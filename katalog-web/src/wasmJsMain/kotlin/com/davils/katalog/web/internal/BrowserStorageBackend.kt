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

import com.davils.katalog.web.WebStorageArea
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding

@DavilsPlatformBinding
internal class BrowserStorageBackend(area: WebStorageArea) : StorageBackend {
    private val code: Int = area.ordinal

    override fun isAvailable(): Boolean = storageOf(code) != null

    override fun length(): Int = storageOf(code)?.let(::storageLength) ?: -1

    override fun keyAt(index: Int, maxLength: Int): String? =
        storageOf(code)?.let { storage -> storageKey(storage = storage, index = index, maxLength = maxLength) }

    override fun read(key: String, maxLength: Int): StorageRead {
        val text = storageOf(code)?.let { storage -> storageRead(storage = storage, key = key, maxLength = maxLength) }
        return StorageRead.decoded(text)
    }

    override fun write(key: String, value: String): BrowserFailure? {
        val storage = storageOf(code) ?: return BrowserFailure.Unavailable
        return storageWrite(storage = storage, key = key, value = value)?.let(::browserFailureOf)
    }

    override fun remove(key: String): BrowserFailure? {
        val storage = storageOf(code) ?: return BrowserFailure.Unavailable
        return storageRemove(storage = storage, key = key)?.let(::browserFailureOf)
    }

    override fun subscribe(maxKeyLength: Int, listener: (StorageNotice) -> Unit): AutoCloseable? {
        val handler = listenStorage(area = code, maxLength = maxKeyLength) { key, isRemoval ->
            listener(StorageNotice(key = key, isRemoval = isRemoval))
        }
        return handler?.let { found -> AutoCloseable { unlistenStorage(found) } }
    }
}

@JsFun(
    """(area) => { try { if (typeof window !== "object" || window === null || typeof document !== "object") return null;
        const storage = area === 0 ? window.localStorage : window.sessionStorage;
        return (storage && typeof storage.getItem === "function") ? storage : null; } catch (e) { return null; } }""",
)
private external fun storageOf(area: Int): JsAny?

@JsFun(
    """(storage) => { try { const length = storage.length; return (Number.isSafeInteger(length) && length >= 0)
        ? length : -1; } catch (e) { return -1; } }""",
)
private external fun storageLength(storage: JsAny): Int

@JsFun(
    """(storage, index, max) => { try { const key = storage.key(index); return (typeof key === "string" &&
        key.length <= max) ? key : null; } catch (e) { return null; } }""",
)
private external fun storageKey(storage: JsAny, index: Int, maxLength: Int): String?

@JsFun(
    """(storage, key, max) => { try { const value = storage.getItem(key); if (value === null) return "1";
        if (typeof value !== "string") return "3"; return value.length > max ? "2" : "0" + value; } catch (e) {
        return "3" + ((e !== null && typeof e === "object" && typeof e.name === "string") ? e.name.slice(0, 64) : ""); }
        }""",
)
private external fun storageRead(storage: JsAny, key: String, maxLength: Int): String

@JsFun(
    """(storage, key, value) => { try { storage.setItem(key, value); return null; } catch (e) {
        return (e !== null && typeof e === "object" && typeof e.name === "string") ? e.name.slice(0, 64)
        : "Error"; } }""",
)
private external fun storageWrite(storage: JsAny, key: String, value: String): String?

@JsFun(
    """(storage, key) => { try { storage.removeItem(key); return null; } catch (e) {
        return (e !== null && typeof e === "object" && typeof e.name === "string") ? e.name.slice(0, 64)
        : "Error"; } }""",
)
private external fun storageRemove(storage: JsAny, key: String): String?

@JsFun(
    """(area, max, callback) => { try { if (typeof window !== "object" || window === null ||
        typeof window.addEventListener !== "function") return null;
        const storage = area === 0 ? window.localStorage : window.sessionStorage; if (!storage) return null;
        const handler = (event) => { try { if (event.storageArea !== storage) return; const key = event.key;
        if (key !== null && (typeof key !== "string" || key.length > max)) return;
        callback(key, event.newValue === null); } catch (e) { } };
        window.addEventListener("storage", handler); return handler; } catch (e) { return null; } }""",
)
private external fun listenStorage(area: Int, maxLength: Int, callback: (String?, Boolean) -> Unit): JsAny?

@JsFun("""(handler) => { try { window.removeEventListener("storage", handler); } catch (e) { } }""")
private external fun unlistenStorage(handler: JsAny)
