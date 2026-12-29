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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileAttributes
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileKey
import com.davils.katalog.files.FileType
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.done
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.recover
import com.davils.katalog.files.internal.disk.then
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import java.nio.file.FileSystems
import java.nio.file.Files

@DavilsPlatformBinding
internal object JdkRenames {
    fun placed(source: JdkDirectory, name: String, destination: JdkDirectory, targetName: String): Raw<Unit> {
        val isDefault = source.path.fileSystem == FileSystems.getDefault()
        if (isDefault && !JdkViews.isDefaultPosix) {
            return movedInPlace(
                source = source,
                name = name,
                destination = destination,
                targetName = targetName,
            )
        }
        return source.attributes(name, isFollowingLinks = false).then { found ->
            val placed = placedAs(
                found = found,
                isDefault = isDefault,
                source = source,
                name = name,
                destination = destination,
                targetName = targetName,
            )
            placed.recover(FileError.Unsupported) { classified(source, destination) }
        }
    }

    private fun placedAs(
        found: FileAttributes,
        isDefault: Boolean,
        source: JdkDirectory,
        name: String,
        destination: JdkDirectory,
        targetName: String,
    ): Raw<Unit> = when (found.type) {
        FileType.RegularFile -> {
            linkedFile(
                source = source,
                name = name,
                key = found.key,
                destination = destination,
                targetName = targetName,
            )
        }

        FileType.Directory -> {
            refusedUnless(isDefault) {
                reserved(source = source, name = name, destination = destination, targetName = targetName)
            }
        }

        FileType.SymbolicLink -> {
            refusedUnless(isDefault) {
                relinked(source = source, name = name, destination = destination, targetName = targetName)
            }
        }

        FileType.Other -> {
            FileError.Unsupported.failed()
        }
    }

    private inline fun refusedUnless(isAllowed: Boolean, action: () -> Raw<Unit>): Raw<Unit> = when (isAllowed) {
        true -> action()
        false -> FileError.Unsupported.failed()
    }

    private fun movedInPlace(
        source: JdkDirectory,
        name: String,
        destination: JdkDirectory,
        targetName: String,
    ): Raw<Unit> = sameStore(source, destination).then { isSameStore ->
        val target = destination.pathOf(targetName)
        when (isSameStore) {
            true -> JdkFailures.attempted { Files.move(source.pathOf(name), target) }.then { done }
            false -> FileError.CrossDevice.failed()
        }
    }

    private fun linkedFile(
        source: JdkDirectory,
        name: String,
        key: FileKey?,
        destination: JdkDirectory,
        targetName: String,
    ): Raw<Unit> {
        val linked = JdkFailures.linked { Files.createLink(destination.pathOf(targetName), source.pathOf(name)) }
        val placed = linked.then { sameKeyed(directory = destination, name = targetName, key = key) }
        return placed.then { source.delete(name, isDirectory = false) }
    }

    private fun sameKeyed(directory: JdkDirectory, name: String, key: FileKey?): Raw<Unit> =
        directory.attributes(name, isFollowingLinks = false).then { linked ->
            val isSame = key == null || linked.key == key
            done.takeIf { isSame } ?: directory.delete(name, isDirectory = false).then {
                FileError.ConfinementBreach.failed()
            }
        }

    private fun reserved(source: JdkDirectory, name: String, destination: JdkDirectory, targetName: String): Raw<Unit> {
        val reservation = destination.createDirectory(targetName, permissions = null).then {
            destination.attributes(targetName, isFollowingLinks = false)
        }
        return reservation.then { reserved ->
            val renamed = JdkFailures.attempted {
                source.moved(
                    name = name,
                    destination = destination,
                    targetName = targetName,
                )
            }
            when (renamed) {
                is Raw.Ok -> {
                    renamed
                }

                is Raw.Failed -> {
                    withdrawn(
                        failure = renamed,
                        directory = destination,
                        name = targetName,
                        key = reserved.key,
                        isDirectory = true,
                    )
                }
            }
        }
    }

    private fun relinked(source: JdkDirectory, name: String, destination: JdkDirectory, targetName: String): Raw<Unit> {
        val created = source.readSymbolicLink(name).then { target ->
            destination.createSymbolicLink(name = targetName, target = target)
        }
        val link = created.then { destination.attributes(targetName, isFollowingLinks = false) }
        return link.then { placed ->
            val removed = source.delete(name, isDirectory = false)
            when (removed) {
                is Raw.Ok -> {
                    removed
                }

                is Raw.Failed -> {
                    withdrawn(
                        failure = removed,
                        directory = destination,
                        name = targetName,
                        key = placed.key,
                        isDirectory = false,
                    )
                }
            }
        }
    }

    private fun withdrawn(
        failure: Raw.Failed,
        directory: JdkDirectory,
        name: String,
        key: FileKey?,
        isDirectory: Boolean,
    ): Raw.Failed {
        val found = directory.attributes(name, isFollowingLinks = false).valueOrNull()
        val isOwn = key != null && found?.key == key
        if (isOwn) directory.delete(name, isDirectory)
        return failure
    }

    private fun classified(source: JdkDirectory, destination: JdkDirectory): Raw<Unit> =
        sameStore(source, destination).then { isSameStore ->
            FileError.Unsupported.failed().takeIf { isSameStore } ?: FileError.CrossDevice.failed()
        }

    private fun sameStore(source: JdkDirectory, destination: JdkDirectory): Raw<Boolean> = JdkFailures.attempted {
        Files.getFileStore(source.path) == Files.getFileStore(destination.path)
    }
}
