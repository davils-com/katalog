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

package com.davils.katalog.local

import com.davils.katalog.core.FileSystemBuilder
import com.davils.katalog.core.mount.MountBuilder
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.directories.StorageArea
import com.davils.katalog.directories.StorageDirectories
import com.davils.katalog.local.internal.binding.ProcessPlatform
import com.davils.katalog.local.internal.provider.LocalPlatform

/**
 * Creates the provider of a directory of the local disk that [block] declares.
 *
 * The root is not touched until the first call of the provider. All providers of a process share one table of locks
 * and load the native library of Katalog once, the only state of the process they keep; see [LocalProvider].
 *
 * @param block declares the provider; it must set [LocalProviderBuilder.root].
 * @return the provider.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration is invalid, such as without
 * a root or with a root in another style than the operating system.
 * @since 1.0.0
 */
public fun localProvider(block: LocalProviderBuilder.() -> Unit): LocalProvider =
    localProvider(ProcessPlatform.current, block)

/**
 * Makes the mount serve the directory of the local disk that [block] declares, through [localProvider].
 *
 * @param block declares the provider; it must set [LocalProviderBuilder.root].
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration is invalid.
 * @since 1.0.0
 */
public fun MountBuilder.local(block: LocalProviderBuilder.() -> Unit) {
    local(ProcessPlatform.current, block)
}

/**
 * Mounts the storage directories of the application under the schemes `config`, `data`, `cache`, `state`, `logs`
 * and `runtime`, each served by a [LocalProvider] whose root is created when it is missing.
 *
 * An area [directories] cannot place, such as [StorageArea.Runtime] on a system without one, is not mounted. The
 * runtime directory is always accessible to its owner only; [block] declares everything else of every provider, such
 * as [LocalProviderBuilder.isOwnerOnly] or [LocalProviderBuilder.durability], and must not set the root.
 *
 * @param directories the directories of the application, from `directories { }`.
 * @param block declares what the providers of every area share.
 * @throws com.davils.kore.core.validation.report.ValidationException if a declaration is invalid.
 * @since 1.0.0
 */
public fun FileSystemBuilder.storage(directories: StorageDirectories, block: LocalProviderBuilder.() -> Unit = {}) {
    storage(directories, ProcessPlatform.current, block)
}

internal fun MountBuilder.local(platform: LocalPlatform, block: LocalProviderBuilder.() -> Unit) {
    provider = localProvider(platform, block)
}

internal fun FileSystemBuilder.storage(
    directories: StorageDirectories,
    platform: LocalPlatform,
    block: LocalProviderBuilder.() -> Unit,
) {
    StorageArea.entries.forEach { area ->
        val path = directories.pathOrNull(area) ?: return@forEach
        mount(Scheme.of(area.identifier)) {
            local(platform) {
                block()
                root = path
                isRootCreated = true
                isOwnerOnly = isOwnerOnly || area == StorageArea.Runtime
            }
        }
    }
}

internal fun localProvider(platform: LocalPlatform, block: LocalProviderBuilder.() -> Unit): LocalProvider {
    val builder = LocalProviderBuilder()
    builder.block()
    val configuration = builder.build()
    val root = checkNotNull(configuration.root)
    return LocalProvider(configuration, root, platform)
}
