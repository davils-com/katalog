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

import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.toResult
import com.davils.katalog.files.internal.disk.using
import kotlinx.coroutines.withContext

/**
 * The files of the local disk: the multiplatform counterpart of `java.nio.file.Files` and `java.io.File`, created by
 * [localFiles] and available on the JVM and on Kotlin/Native, not on Wasm.
 *
 * Every operation is a suspending function that runs its calls of the operating system in
 * [LocalFilesConfiguration.context] and returns a [FilesResult]; none throws, except for a cancellation of the
 * calling coroutine and an argument a caller got wrong, such as a range outside an array. A path must be written in
 * [style]; a relative path is resolved against the current directory of the process when the operation runs. The
 * operations live in extension functions grouped by topic: queries, attributes, entries, content, trees and the
 * system.
 *
 * Nothing is cached: every operation reads the disk again, so a result may be stale as soon as it returns, and a check
 * followed by an action, such as [exists] before [createFile], is never atomic. Code that must not be redirected by a
 * concurrent change of the disk works through a [SecureDirectory], which resolves names relative to an open directory
 * without following links; [capabilities] tells how far the backend guarantees that.
 *
 * Every read of a whole file, every listing and every walk is bounded by the limits of [configuration]. An instance
 * holds no resources of its own and is safe to share between coroutines and threads; the channels, directories and
 * locks it opens must be closed by the caller.
 *
 * @property configuration the validated configuration.
 * @param backend the backend that reaches the disk of the running program.
 * @since 2.0.0
 */
public class LocalFiles internal constructor(
    public val configuration: LocalFilesConfiguration,
    internal val backend: FileBackend,
) {
    /**
     * What the backend of this disk guarantees.
     *
     * @since 2.0.0
     */
    public val capabilities: FilesCapabilities get() = backend.capabilities

    /**
     * The style of the paths of this disk, the style of the running program.
     *
     * @since 2.0.0
     */
    public val style: PathStyle get() = backend.style

    internal suspend fun <T> performed(path: FilePath?, block: () -> Raw<T>): FilesResult<T> =
        withContext(configuration.context) { block() }.toResult(path)

    internal fun absoluteOf(path: FilePath): Raw<FilePath> {
        val isForeign = path.style != backend.style
        if (isForeign) return FileError.InvalidPath.failed()
        return when (path.isAbsolute) {
            true -> Raw.Ok(path)
            false -> backend.absolute(path)
        }
    }

    internal fun <T> located(path: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> =
        absoluteOf(path).then { absolute -> locatedAbsolute(absolute, action) }

    internal fun <T> locatedAbsolute(absolute: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> {
        val name = absolute.name ?: return locatedRoot(absolute, action)
        val parent = absolute.parent ?: absolute
        return backend.openDirectory(parent).then { directory -> directory.using { action(it, name) } }
    }

    internal fun <T> directoryAt(path: FilePath, action: (DirectoryHandle) -> Raw<T>): Raw<T> {
        val opened = absoluteOf(path).then { absolute -> backend.openDirectory(absolute) }
        return opened.then { directory -> directory.using(action) }
    }

    private fun <T> locatedRoot(absolute: FilePath, action: (DirectoryHandle, String) -> Raw<T>): Raw<T> {
        val opened = backend.openDirectory(absolute)
        return opened.then { root -> root.using { action(it, ".") } }
    }

    override fun toString(): String = "LocalFiles(style=$style, capabilities=$capabilities)"
}
