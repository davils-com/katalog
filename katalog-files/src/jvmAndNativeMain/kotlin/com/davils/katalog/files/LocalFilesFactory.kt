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

import com.davils.katalog.files.internal.disk.platformBackend
import kotlin.coroutines.CoroutineContext

/**
 * Creates the files of the local disk, every call of the operating system running in [context].
 *
 * Creating them reads nothing from the disk and starts nothing; on the JVM the native library `katalog_files` is
 * loaded once per process, on Linux, macOS and Windows, and the files fall back to `java.nio` of the JDK
 * ([FilesBackend.Jdk]) where it cannot be loaded.
 *
 * @param context the context every blocking call runs in, such as `Dispatchers.IO`.
 * @param block declares the limits.
 * @return the files of the local disk.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit is out of range; the report names
 * every violation.
 * @since 2.0.0
 */
public fun localFiles(context: CoroutineContext, block: LocalFilesBuilder.() -> Unit = {}): LocalFiles {
    val builder = LocalFilesBuilder(context)
    builder.block()
    return LocalFiles(configuration = builder.build(), backend = platformBackend())
}
