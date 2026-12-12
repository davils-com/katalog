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
 * What carries out the operations of [LocalFiles].
 *
 * @since 2.0.0
 */
public enum class FilesBackend {
    /**
     * `java.nio` of the JDK, on the JVM where the native library of Katalog is not available.
     *
     * The JDK reports some errors of the operating system only as the text of `strerror`, which follows the locale
     * of the process; such an error is classified when the text is English and is [FileError.Failed] otherwise.
     * The JDK also refuses overlapping locks of two channels of one process even when both are shared, so
     * [FileChannel.tryLock] returns `null` for the second.
     *
     * @since 2.0.0
     */
    Jdk,

    /**
     * `java.nio` of the JDK together with the native library of Katalog for what the JDK cannot do.
     *
     * @since 2.0.0
     */
    JdkWithNative,

    /**
     * The system calls of POSIX, on Linux and macOS under Kotlin/Native.
     *
     * @since 2.0.0
     */
    Posix,

    /**
     * The system calls of Windows under Kotlin/Native, every entry opened relative to an open directory handle
     * through the native API of Windows.
     *
     * @since 2.0.0
     */
    Windows,
}
