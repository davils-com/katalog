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

package com.davils.katalog.web

/**
 * The Web Storage area of the origin that a [WebStorage] reads and writes.
 *
 * @since 1.0.0
 */
public enum class WebStorageArea {
    /**
     * `localStorage`: kept across sessions of the browser and shared by every tab and window of the origin.
     *
     * @since 1.0.0
     */
    Local,

    /**
     * `sessionStorage`: kept for one tab and its session only, and cleared when the tab is closed.
     *
     * @since 1.0.0
     */
    Session,
}
