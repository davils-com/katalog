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

package com.davils.katalog.core

import com.davils.katalog.core.file.FileException
import com.davils.katalog.core.file.FileResult
import kotlinx.coroutines.CoroutineScope

/**
 * Creates a file system whose work runs in children of [scope] and attaches the mounts [block] declares, in the order
 * they were declared.
 *
 * ```kotlin
 * val files = fileSystem(scope) {
 *     mount(Scheme.of("memory")) { memory() }
 *     limits { maxFileSize = 16L shl 20 }
 * }
 * files.writeText(Path.parse("memory://notes/today.md"), "# Today")
 * ```
 *
 * @param scope the scope of the refreshes and the watchers; the file system never chooses a dispatcher of its own.
 * @param block declares the mounts, the openers, the rules, the limits and the telemetry.
 * @return the file system, open until [FileSystem.close].
 * @throws com.davils.kore.core.validation.report.ValidationException if a declaration breaks a rule; the report lists
 * every problem.
 * @throws FileException if a declared mount cannot be attached, such as an archive that cannot be opened; the file
 * system is closed again before.
 * @since 1.0.0
 */
public suspend fun fileSystem(scope: CoroutineScope, block: FileSystemBuilder.() -> Unit = {}): FileSystem {
    val builder = FileSystemBuilder(scope)
    builder.block()
    val created = FileSystem(builder.build())
    val attached = created.attachDeclared()
    if (attached is FileResult.Failure) created.close()
    if (attached is FileResult.Failure) throw FileException(attached.path, attached.failure)
    return created
}
