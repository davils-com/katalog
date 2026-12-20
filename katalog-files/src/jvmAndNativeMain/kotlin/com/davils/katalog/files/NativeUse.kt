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

package com.davils.katalog.files

/**
 * Whether a [Disk] on the JVM runs on the native library `katalog_files`, declared as `native` of [Disk].
 *
 * The native library carries the confined backends of POSIX and Windows, which open every entry relative to an open
 * directory, the same as Kotlin/Native does; `java.nio` of the JDK is the fallback, with the guarantees
 * [FilesCapabilities] tells. On Kotlin/Native the system calls are the only backend: [Prefer] and [Require] use them,
 * and [Never] is refused there.
 *
 * @since 2.0.0
 */
public enum class NativeUse {
    /**
     * Run on the native library where it loads, and on `java.nio` of the JDK elsewhere; the default.
     *
     * @since 2.0.0
     */
    Prefer,

    /**
     * Run on the native library, and refuse to create the disk where it does not load.
     *
     * @since 2.0.0
     */
    Require,

    /**
     * Run on `java.nio` of the JDK without loading the native library, so that the JDK warns of no native access.
     *
     * @since 2.0.0
     */
    Never,
}
