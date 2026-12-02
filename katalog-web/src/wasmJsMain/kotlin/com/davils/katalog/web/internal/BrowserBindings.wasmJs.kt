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

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.davils.katalog.web.internal

import com.davils.katalog.web.WebStorageArea

internal actual fun storageBackendOf(area: WebStorageArea): StorageBackend = BrowserStorageBackend(area)

internal actual fun opfsBackend(): OpfsBackend = BrowserOpfsBackend

internal actual fun lockBackend(): LockBackend = BrowserLockBackend

internal actual fun broadcastBackend(): BroadcastBackend = BrowserBroadcastBackend

internal actual fun observerBackend(): ObserverBackend = BrowserObserverBackend

internal actual fun browserFeatures(): BrowserFeatures = BrowserFeatures.decoded(featureMask())

@JsFun(
    """() => { try { const isWindow = typeof window === "object" && window !== null && typeof document === "object" &&
        document !== null; const isWorker = typeof WorkerGlobalScope === "function" &&
        globalThis instanceof WorkerGlobalScope; if (!isWindow && !isWorker) return 0;
        const navigator = globalThis.navigator; const storage = navigator ? navigator.storage : undefined; let mask = 0;
        try { if (isWindow && window.localStorage) mask |= 1; } catch (e) { }
        if (storage) mask |= 2; if (storage && typeof storage.getDirectory === "function") mask |= 4;
        if (typeof FileSystemFileHandle === "function") { const file = FileSystemFileHandle.prototype;
        if (typeof file.createWritable === "function") mask |= 8;
        if (typeof file.createSyncAccessHandle === "function") mask |= 16; }
        if (typeof FileSystemHandle === "function" && typeof FileSystemHandle.prototype.move === "function") mask |= 32;
        if (navigator && navigator.locks && typeof navigator.locks.request === "function") mask |= 64;
        if (typeof BroadcastChannel === "function") mask |= 128;
        if (typeof FileSystemObserver === "function") mask |= 256; return mask; } catch (e) { return 0; } }""",
)
private external fun featureMask(): Int
