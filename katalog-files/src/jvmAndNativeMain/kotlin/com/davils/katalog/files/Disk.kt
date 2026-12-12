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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.AbsoluteLocator
import com.davils.katalog.files.internal.disk.FileBackend
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.Spot
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.homeText
import com.davils.katalog.files.internal.disk.orThrow
import com.davils.katalog.files.internal.disk.then
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

/**
 * The local disk, created by [Disk]: the entry point to its files, directories, links and stores, on the JVM and on
 * Kotlin/Native, not on Wasm.
 *
 * A disk hands out handles without reading anything: [file], [directory], [entry] and [link] bind a path to the disk,
 * and every operation hangs off the handle, where the completion of the IDE shows it. Paths may be absolute or
 * relative; a relative path is resolved against the current directory of the process when an operation runs. A path of
 * another [PathStyle] fails with [FileError.InvalidPath]. Shortcuts for one-off calls, such as `disk.readText(path)`,
 * live in extension functions of [Disk].
 *
 * Every operation suspends and runs its calls of the operating system in [DiskConfiguration.context]; it returns its
 * value or throws a [FileException] that names the error, the path, the operation and a remedy. The defaults are safe:
 * writes are atomic and durable, changes never follow a symbolic link at the last name of their path, every read,
 * listing and walk is bounded by [DiskConfiguration.limits] and every wait for a lock by [DiskConfiguration.locks].
 *
 * Nothing is cached: every operation reads the disk again, so a result may be stale as soon as it returns, and a check
 * followed by an action is never atomic. Code that must not be redirected by a concurrent change of the disk works
 * inside [DiskDirectory.confined]; [capabilities] tells how far the backend guarantees that. A disk holds no resources
 * of its own and is safe to share between coroutines and threads.
 *
 * @property configuration the validated configuration.
 * @property backend the backend that calls the operating system.
 * @since 2.0.0
 */
public class Disk internal constructor(
    public val configuration: DiskConfiguration,
    internal val backend: FileBackend,
) {
    internal val locator: AbsoluteLocator = AbsoluteLocator(backend)

    /**
     * What the backend of this disk guarantees: the backend, confinement, POSIX and DOS attributes and native watches.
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

    /**
     * The home directory of the user: `HOME` on POSIX, `USERPROFILE` on Windows and `user.home` on the JVM.
     *
     * Reading it reads the environment of the process, not the disk.
     *
     * @throws FileException if the environment names no home directory or no absolute path, with
     * [FileError.NotFound] or [FileError.InvalidPath] and [FileOperation.Locate].
     * @since 2.0.0
     */
    public val home: DiskDirectory get() = located { homeOf() }

    /**
     * The temporary directory of the process: `TMPDIR` or `/tmp` on POSIX, `GetTempPath2W` on Windows and
     * `java.io.tmpdir` on the JVM.
     *
     * @throws FileException if the directory cannot be found, with [FileOperation.Locate].
     * @since 2.0.0
     */
    public val temp: DiskDirectory get() = located { backend.temporaryDirectory() }

    /**
     * The current directory of the process, absolute.
     *
     * @throws FileException if the directory cannot be found, with [FileOperation.Locate].
     * @since 2.0.0
     */
    public val current: DiskDirectory get() = located { backend.absolute(FilePath.parse(text = "", style = style)) }

    /**
     * The roots of the disk: `/` on POSIX, every drive on Windows.
     *
     * @throws FileException if the roots cannot be read, with [FileOperation.Locate].
     * @since 2.0.0
     */
    public val roots: List<DiskDirectory>
        get() {
            val found = backend.roots().orThrow(path = null, operation = FileOperation.Locate)
            return found.map(::directory).immutableList()
        }

    /**
     * Returns the handle of the file at [path], without reading the disk.
     *
     * @param path the path of the file.
     * @return the handle.
     * @since 2.0.0
     */
    public fun file(path: FilePath): DiskFile = DiskFile(spotOf(path))

    /**
     * Returns the handle of the file at the path [path] parses to in the [style] of this disk.
     *
     * @param path the text of the path.
     * @return the handle.
     * @throws IllegalArgumentException if [path] is no path of the style of this disk.
     * @since 2.0.0
     */
    public fun file(path: String): DiskFile = file(FilePath.parse(path, style))

    /**
     * Returns the handle of the directory at [path], without reading the disk.
     *
     * @param path the path of the directory.
     * @return the handle.
     * @since 2.0.0
     */
    public fun directory(path: FilePath): DiskDirectory = DiskDirectory(spotOf(path))

    /**
     * Returns the handle of the directory at the path [path] parses to in the [style] of this disk.
     *
     * @param path the text of the path.
     * @return the handle.
     * @throws IllegalArgumentException if [path] is no path of the style of this disk.
     * @since 2.0.0
     */
    public fun directory(path: String): DiskDirectory = directory(FilePath.parse(path, style))

    /**
     * Returns the handle of the entry at [path] of a type not known yet, without reading the disk; [DiskEntry.resolve]
     * finds its type.
     *
     * @param path the path of the entry.
     * @return the handle.
     * @since 2.0.0
     */
    public fun entry(path: FilePath): DiskEntry = DiskEntry(spotOf(path))

    /**
     * Returns the handle of the entry at the path [path] parses to in the [style] of this disk.
     *
     * @param path the text of the path.
     * @return the handle.
     * @throws IllegalArgumentException if [path] is no path of the style of this disk.
     * @since 2.0.0
     */
    public fun entry(path: String): DiskEntry = entry(FilePath.parse(path, style))

    /**
     * Returns the handle of the symbolic link at [path], without reading the disk.
     *
     * @param path the path of the link.
     * @return the handle.
     * @since 2.0.0
     */
    public fun link(path: FilePath): DiskLink = DiskLink(spotOf(path))

    /**
     * Returns the handle of the symbolic link at the path [path] parses to in the [style] of this disk.
     *
     * @param path the text of the path.
     * @return the handle.
     * @throws IllegalArgumentException if [path] is no path of the style of this disk.
     * @since 2.0.0
     */
    public fun link(path: String): DiskLink = link(FilePath.parse(path, style))

    /**
     * Returns the file store the entry at [path] lies on, the counterpart of `Files.getFileStore` and of the space
     * queries of `java.io.File`: `disk.store(path).free >= 1.gibibytes`.
     *
     * @param path the path of an existing entry.
     * @return the store.
     * @throws FileException if the entry does not exist or the store cannot be read, with [FileOperation.Locate].
     * @since 2.0.0
     */
    public suspend fun store(path: FilePath): Store {
        val spot = spotOf(path)
        val found = spot.run(FileOperation.Locate) { spot.absolute().then { absolute -> backend.store(absolute) } }
        return Store(found)
    }

    internal fun spotOf(path: FilePath): Spot = Spot(disk = this, path = path, target = path, locator = locator)

    private fun located(find: () -> Raw<FilePath>): DiskDirectory =
        directory(find().orThrow(path = null, operation = FileOperation.Locate))

    private fun homeOf(): Raw<FilePath> {
        val text = homeText() ?: return FileError.NotFound.failed()
        val path = FilePath.parseOrNull(text, style)?.takeIf { found -> found.isAbsolute }
        return path?.let { found -> Raw.Ok(found) } ?: FileError.InvalidPath.failed()
    }

    override fun toString(): String = "Disk(style=$style, capabilities=$capabilities)"
}
