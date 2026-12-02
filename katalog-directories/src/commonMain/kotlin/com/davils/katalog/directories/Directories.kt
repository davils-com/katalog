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
 * Resolves the storage directories of an application on the host it runs on.
 *
 * ```kotlin
 * val directories = directories { application = "inventory" }
 * val settings: HostPath = directories.path(StorageArea.Config).resolve("settings.yaml")
 * java.nio.file.Files.readString(settings.toNioPath())
 * ```
 *
 * The result only names directories: nothing is read from or written to the disk, and the paths work with every API
 * of the operating system without a file system of Katalog. Where a directory comes from, for each operating system and
 * area, is described by [StorageArea] and [StorageDirectories.systemPaths]; overrides win over a [portable root]
 * [DirectoriesBuilder.portableRoot], which wins over the conventions of the operating system.
 *
 * @param block declares the application, its overrides and, for tests, the environment and the host.
 * @return the directories of the application.
 * @throws com.davils.kore.core.validation.report.ValidationException if a declaration breaks a rule; the report lists
 * every problem and never a path.
 * @since 1.0.0
 */
public fun directories(block: DirectoriesBuilder.() -> Unit): StorageDirectories {
    val builder = DirectoriesBuilder()
    builder.block()
    return DirectoryResolution(builder.build()).resolve()
}
