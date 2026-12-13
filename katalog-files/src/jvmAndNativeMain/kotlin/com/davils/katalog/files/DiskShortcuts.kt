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

import com.davils.katalog.files.internal.disk.Trees

/**
 * Reads the whole file at [path] as UTF-8 text, the shortcut of `file(path).readText()`.
 *
 * @param path the path of the file.
 * @return the text.
 * @throws FileException as [DiskFile.readText] does.
 * @since 2.0.0
 */
public suspend fun Disk.readText(path: FilePath): String = file(path).readText()

/**
 * Reads the whole file at [path] as UTF-8 text, or returns `null` when it is missing, the shortcut of
 * `file(path).readTextOrNull()`.
 *
 * @param path the path of the file.
 * @return the text, or `null`.
 * @throws FileException as [DiskFile.readTextOrNull] does.
 * @since 2.0.0
 */
public suspend fun Disk.readTextOrNull(path: FilePath): String? = file(path).readTextOrNull()

/**
 * Reads the whole file at [path] as bytes, the shortcut of `file(path).readBytes()`.
 *
 * @param path the path of the file.
 * @return the content.
 * @throws FileException as [DiskFile.readBytes] does.
 * @since 2.0.0
 */
public suspend fun Disk.readBytes(path: FilePath): ByteArray = file(path).readBytes()

/**
 * Reads the file at [path] as lines of UTF-8 text, the shortcut of `file(path).readLines()`.
 *
 * @param path the path of the file.
 * @return the lines.
 * @throws FileException as [DiskFile.readLines] does.
 * @since 2.0.0
 */
public suspend fun Disk.readLines(path: FilePath): List<String> = file(path).readLines()

/**
 * Writes [text] as UTF-8 to the file at [path], atomically and durably, the shortcut of `file(path).write(text)`.
 *
 * @param path the path of the file.
 * @param text the text.
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @throws FileException as [DiskFile.write] does.
 * @since 2.0.0
 */
public suspend fun Disk.write(path: FilePath, text: String, options: WriteOptions.() -> Unit = {}) {
    file(path).write(text, options)
}

/**
 * Writes [bytes] to the file at [path], atomically and durably, the shortcut of `file(path).write(bytes)`.
 *
 * @param path the path of the file.
 * @param bytes the content.
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @throws FileException as [DiskFile.write] does.
 * @since 2.0.0
 */
public suspend fun Disk.write(path: FilePath, bytes: ByteArray, options: WriteOptions.() -> Unit = {}) {
    file(path).write(bytes, options)
}

/**
 * Writes [text] as UTF-8 at the end of the file at [path], the shortcut of `file(path).append(text)`.
 *
 * @param path the path of the file.
 * @param text the text.
 * @throws FileException as [DiskFile.append] does.
 * @since 2.0.0
 */
public suspend fun Disk.append(path: FilePath, text: String) {
    file(path).append(text)
}

/**
 * Tells whether an entry exists at [path], following a symbolic link at its last name.
 *
 * @param path the path.
 * @return whether it exists.
 * @throws FileException as [Entry.exists] does.
 * @since 2.0.0
 */
public suspend fun Disk.exists(path: FilePath): Boolean = file(path).exists()

/**
 * Reads what is known about the entry at [path], following a symbolic link at its last name.
 *
 * @param path the path.
 * @return the information.
 * @throws FileException as [Entry.info] does.
 * @since 2.0.0
 */
public suspend fun Disk.info(path: FilePath): FileInfo = file(path).info()

/**
 * Reads what is known about the entry at [path], or returns `null` when it is missing.
 *
 * @param path the path.
 * @return the information, or `null`.
 * @throws FileException as [Entry.infoOrNull] does.
 * @since 2.0.0
 */
public suspend fun Disk.infoOrNull(path: FilePath): FileInfo? = file(path).infoOrNull()

/**
 * Deletes the file, link or empty directory at [path].
 *
 * @param path the path.
 * @throws FileException as [Entry.delete] does.
 * @since 2.0.0
 */
public suspend fun Disk.delete(path: FilePath) {
    entry(path).delete()
}

/**
 * Deletes the file, link or empty directory at [path] if it exists.
 *
 * @param path the path.
 * @return whether an entry was deleted.
 * @throws FileException as [Entry.deleteIfExists] does.
 * @since 2.0.0
 */
public suspend fun Disk.deleteIfExists(path: FilePath): Boolean = entry(path).deleteIfExists()

/**
 * Deletes the entry at [path] with everything in it, never following a symbolic link.
 *
 * @param path the path.
 * @return the number of entries deleted, `0` when nothing existed.
 * @throws FileException as [DiskDirectory.deleteRecursively] does.
 * @since 2.0.0
 */
public suspend fun Disk.deleteRecursively(path: FilePath): Int = entry(path).deleteRecursively()

/**
 * Lists the entries of the directory at [path], the shortcut of `directory(path).list()`.
 *
 * @param path the path of the directory.
 * @return the entries.
 * @throws FileException as [DiskDirectory.list] does.
 * @since 2.0.0
 */
public suspend fun Disk.list(path: FilePath): List<Entry> = directory(path).list()

/**
 * Copies the file, directory or link at [from] to [to], whatever its type: `disk.copy(from, to) { overwrite() }`.
 *
 * A symbolic link at [from] is followed, as reads are; below a directory, links are copied as links.
 *
 * @param from the source.
 * @param to the target.
 * @param options declares what happens to existing entries, whether attributes are kept and whether missing
 * parents are created.
 * @throws FileException as [DiskDirectory.copyTo] does.
 * @since 2.0.0
 */
public suspend fun Disk.copy(from: FilePath, to: FilePath, options: CopyOptions.() -> Unit = {}) {
    val declared = CopyOptions().apply(options)
    val target = spotOf(to)
    target.run(FileOperation.Copy) {
        Trees.copied(source = spotOf(from), target = target, options = declared, isFollowingRoot = true)
    }
}

/**
 * Moves the entry at [from] to [to] with one atomic rename, whatever its type, as [MoveOptions] describes:
 * `disk.move(from, to) { overwrite() }`.
 *
 * @param from the source.
 * @param to the target.
 * @param options declares whether an existing target is replaced, whether a move across file stores may copy and
 * whether missing parents are created.
 * @throws FileException as [DiskEntry.moveTo] does.
 * @since 2.0.0
 */
public suspend fun Disk.move(from: FilePath, to: FilePath, options: MoveOptions.() -> Unit = {}) {
    entry(from).moveTo(entry(to), options)
}

/**
 * Creates the directory at [path] with every missing parent unless it exists, the shortcut of
 * `directory(path).ensureExists()`.
 *
 * @param path the path of the directory.
 * @return the directory.
 * @throws FileException as [DiskDirectory.ensureExists] does.
 * @since 2.0.0
 */
public suspend fun Disk.ensureDirectory(path: FilePath): DiskDirectory {
    val directory = directory(path)
    directory.ensureExists()
    return directory
}
