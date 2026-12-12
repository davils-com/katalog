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

import com.davils.katalog.web.WebStorageArea

internal actual fun storageBackendOf(area: WebStorageArea): StorageBackend = UnavailableBrowser

internal actual fun opfsBackend(): OpfsBackend = UnavailableBrowser

internal actual fun lockBackend(): LockBackend = UnavailableBrowser

internal actual fun broadcastBackend(): BroadcastBackend = UnavailableBrowser

internal actual fun observerBackend(): ObserverBackend = UnavailableBrowser

internal actual fun browserFeatures(): BrowserFeatures = BrowserFeatures.NONE
