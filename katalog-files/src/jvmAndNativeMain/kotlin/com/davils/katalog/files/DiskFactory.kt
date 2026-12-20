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

import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.jdkBackend
import com.davils.katalog.files.internal.disk.platformBackend
import kotlin.coroutines.CoroutineContext

/**
 * Creates the local disk, every call of the operating system running in [context]:
 * `Disk(Dispatchers.IO) { limits { maxReadSize = 64.mebibytes }; locks { timeout = 30.seconds } }`.
 *
 * Creating it reads nothing from the disk and starts nothing. On the JVM the native library `katalog_files` is loaded
 * once per process, on Linux, macOS and Windows, but never for a disk with [NativeUse.Never]; the disk falls back to
 * `java.nio` of the JDK ([FilesBackend.Jdk]) where it cannot be loaded, unless [NativeUse.Require] refuses that.
 *
 * @param context the context every blocking call runs in, such as `Dispatchers.IO`.
 * @param block declares the limits, the locks and the use of the native library.
 * @return the disk.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit or the lock timing is out of range;
 * the report names every violation.
 * @throws FileException if the backend [DiskBuilder.native] asks for is not available, with [FileError.Unsupported]
 * and [FileOperation.Configure].
 * @since 2.0.0
 */
public fun Disk(context: CoroutineContext, block: DiskBuilder.() -> Unit = {}): Disk {
    val builder = DiskBuilder(context)
    builder.block()
    val configuration = builder.build()
    val native = configuration.native
    val backend = jdkBackend().takeIf { native == NativeUse.Never } ?: platformBackend()
    return Disk(configuration = configuration, backend = selectedBackend(backend, native))
}

internal fun selectedBackend(platform: FileBackend, native: NativeUse): FileBackend {
    val isJdk = platform.capabilities.backend == FilesBackend.Jdk
    val selected = when (native) {
        NativeUse.Prefer -> platform
        NativeUse.Require -> platform.takeUnless { isJdk }
        NativeUse.Never -> platform.takeIf { isJdk } ?: platform.fallback
    }
    return selected ?: throw FileException(
        error = FileError.Unsupported,
        path = null,
        operation = FileOperation.Configure,
        systemCode = null,
    )
}
