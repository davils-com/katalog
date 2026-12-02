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

package com.davils.katalog.directories

/**
 * Why a [StorageArea] has no directory.
 *
 * @since 1.0.0
 */
public enum class StorageGap {
    /**
     * The home directory of the user is unknown or no absolute path, so no directory of the user can be derived.
     *
     * @since 1.0.0
     */
    HomeUnknown,

    /**
     * The operating system is unknown or has no convention Katalog follows, such as Android or iOS.
     *
     * @since 1.0.0
     */
    SystemUnknown,

    /**
     * The program runs where no directory of the operating system can be reached: in a browser, in a web worker or in
     * an unknown WebAssembly host.
     *
     * @since 1.0.0
     */
    RuntimeUnsupported,
}
