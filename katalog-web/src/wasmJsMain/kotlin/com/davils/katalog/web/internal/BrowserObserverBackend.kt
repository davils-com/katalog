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

@DavilsPlatformBinding
internal object BrowserObserverBackend : ObserverBackend {
    override fun observe(
        directory: OpfsDirectory,
        maxPathLength: Int,
        listener: (ObservedChange) -> Unit,
    ): AutoCloseable? {
        val handle = (directory as? BrowserDirectory)?.handle
        val observer = handle?.let { found ->
            browserScope()?.let { scope ->
                startObserver(scope = scope, handle = found, maxLength = maxPathLength) { type, path, movedFrom ->
                    listener(ObservedChange(type = type, path = path, movedFrom = movedFrom))
                }
            }
        }
        return observer?.let { started -> AutoCloseable { stopObserver(started) } }
    }
}

@JsFun(
    """(scope, handle, max, callback) => { try { if (typeof scope.FileSystemObserver !== "function") return null;
        const pathOf = (components) => { if (!Array.isArray(components)) return null; const text = components.join("/");
        return text.length <= max ? text : null; };
        const observer = new scope.FileSystemObserver((records) => { try { for (const record of records) {
        callback(String(record.type).slice(0, 32), pathOf(record.relativePathComponents),
        pathOf(record.relativePathMovedFrom)); } } catch (e) { } });
        const started = observer.observe(handle, { recursive: true });
        if (started && typeof started.catch === "function") started.catch(() => { }); return observer; }
        catch (e) { return null; } }""",
)
private external fun startObserver(
    scope: JsAny,
    handle: JsAny,
    maxLength: Int,
    callback: (String, String?, String?) -> Unit,
): JsAny?

@JsFun("(observer) => { try { observer.disconnect(); } catch (e) { } }")
private external fun stopObserver(observer: JsAny)
