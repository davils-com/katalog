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

package com.davils.katalog.files.internal.jdk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.disk
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.scratch
import com.davils.katalog.files.toNioPath
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions

private const val ENTRY: String = "entry"
private const val TARGET: String = "target"
private const val INNER: String = "inner"
private const val KEPT: String = "kept"
private const val MOVED: String = "moved"
private const val POINTED: String = "pointed"
private const val SOURCE: String = "source"
private const val DESTINATION: String = "destination"

private val isPosix: Boolean = JdkViews.isDefaultPosix
private val isUnprivileged: Boolean = System.getProperty("user.name") != "root"

private fun renamed(directory: Path, name: String = ENTRY, into: Path = directory) = JdkDirectory(
    stream = null,
    path = directory,
).rename(name = name, target = JdkDirectory(stream = null, path = into), targetName = TARGET, isReplacing = false)

private fun occupied(directory: Path): List<Pair<String, () -> Any>> {
    val target = directory.resolve(TARGET)
    return listOf(
        "a file" to { Files.writeString(target, KEPT) },
        "an empty directory" to { Files.createDirectory(target) },
        "a directory with entries" to { Files.writeString(Files.createDirectory(target).resolve(INNER), KEPT) },
        "a link" to { Files.createSymbolicLink(target, Path.of(KEPT)) },
    )
}

private fun listed(directory: Path): List<String> = Files.list(directory).use { entries ->
    val names = entries.map { entry -> entry.fileName.toString() }
    names.toList()
}

private fun snapshot(target: Path): List<String> {
    if (Files.isSymbolicLink(target)) return listOf(Files.readSymbolicLink(target).toString())
    val isDirectory = Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)
    return when (isDirectory) {
        true -> listed(target)
        false -> listOf(Files.readString(target))
    }
}

private fun cleared(target: Path) {
    val isDirectory = Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)
    if (isDirectory) Files.list(target).use { entries -> entries.forEach(Files::delete) }
    Files.delete(target)
}

private fun <T> readOnly(directory: Path, block: () -> T): T {
    Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"))
    return try {
        block()
    } finally {
        Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"))
    }
}

class JdkRenamesTest : FunSpec({
    val local = disk()

    context("a file") {
        test("is linked into place by path and never replaces an existing target").config(enabledIf = { isPosix }) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                Files.writeString(path.resolve(ENTRY), MOVED)

                occupied(path).forEach { [kind, occupy] ->
                    occupy()
                    val before = snapshot(path.resolve(TARGET))

                    withClue(kind) { renamed(path).errorOrNull() shouldBe FileError.AlreadyExists }
                    snapshot(path.resolve(TARGET)) shouldBe before
                    cleared(path.resolve(TARGET))
                }
                val placed = renamed(path)

                placed.errorOrNull() shouldBe null
                Files.exists(path.resolve(ENTRY)) shouldBe false
                Files.readString(path.resolve(TARGET)) shouldBe MOVED
            }
        }

        test("fails as unsupported where the file system has no hard links") {
            local.scratch { directory ->
                val archive = directory.path.toNioPath().resolve("archive.zip")
                FileSystems.newFileSystem(archive, mapOf("create" to "true")).use { zip ->
                    Files.createFile(zip.getPath(ENTRY))
                    Files.createDirectory(zip.getPath(INNER))

                    val file = renamed(zip.getPath("/"))
                    val folder = renamed(zip.getPath("/"), name = INNER)

                    file.errorOrNull() shouldBe FileError.Unsupported
                    folder.errorOrNull() shouldBe FileError.Unsupported
                    Files.exists(zip.getPath(ENTRY)) shouldBe true
                    Files.exists(zip.getPath(INNER)) shouldBe true
                }
            }
        }
    }

    context("a directory") {
        test("reserves the target and never replaces an existing entry of any kind").config(enabledIf = { isPosix }) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                Files.writeString(Files.createDirectory(path.resolve(ENTRY)).resolve(INNER), MOVED)

                occupied(path).forEach { [kind, occupy] ->
                    occupy()
                    val before = snapshot(path.resolve(TARGET))

                    withClue(kind) { renamed(path).errorOrNull() shouldBe FileError.AlreadyExists }
                    snapshot(path.resolve(TARGET)) shouldBe before
                    snapshot(path.resolve(ENTRY)) shouldContainExactly listOf(INNER)
                    cleared(path.resolve(TARGET))
                }
                val placed = renamed(path)

                placed.errorOrNull() shouldBe null
                Files.exists(path.resolve(ENTRY)) shouldBe false
                Files.readString(path.resolve(TARGET).resolve(INNER)) shouldBe MOVED
            }
        }

        test("removes its reservation when the rename fails").config(enabledIf = { isPosix }) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                val source = Files.createDirectory(path.resolve(ENTRY))

                val placed = renamed(path, into = source)

                placed.errorOrNull() shouldBe FileError.Failed
                Files.exists(source.resolve(TARGET)) shouldBe false
                Files.isDirectory(source) shouldBe true
            }
        }

        test("removes its reservation when the source may not be changed").config(
            enabledIf = { isPosix && isUnprivileged },
        ) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                val source = Files.createDirectory(path.resolve(SOURCE))
                val destination = Files.createDirectory(path.resolve(DESTINATION))
                Files.createDirectory(source.resolve(ENTRY))

                val placed = readOnly(source) { renamed(source, into = destination) }

                placed.errorOrNull() shouldBe FileError.AccessDenied
                Files.exists(destination.resolve(TARGET)) shouldBe false
                Files.isDirectory(source.resolve(ENTRY)) shouldBe true
            }
        }
    }

    context("a link") {
        test("is created anew at the target and never replaces an existing entry").config(enabledIf = { isPosix }) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                Files.createSymbolicLink(path.resolve(ENTRY), Path.of(POINTED))

                occupied(path).forEach { [kind, occupy] ->
                    occupy()
                    val before = snapshot(path.resolve(TARGET))

                    withClue(kind) { renamed(path).errorOrNull() shouldBe FileError.AlreadyExists }
                    snapshot(path.resolve(TARGET)) shouldBe before
                    Files.readSymbolicLink(path.resolve(ENTRY)) shouldBe Path.of(POINTED)
                    cleared(path.resolve(TARGET))
                }
                val placed = renamed(path)

                placed.errorOrNull() shouldBe null
                Files.exists(path.resolve(ENTRY), LinkOption.NOFOLLOW_LINKS) shouldBe false
                Files.readSymbolicLink(path.resolve(TARGET)) shouldBe Path.of(POINTED)
            }
        }

        test("withdraws the new link when the old one cannot be removed").config(
            enabledIf = { isPosix && isUnprivileged },
        ) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                val source = Files.createDirectory(path.resolve(SOURCE))
                val destination = Files.createDirectory(path.resolve(DESTINATION))
                Files.createSymbolicLink(source.resolve(ENTRY), Path.of(POINTED))

                val placed = readOnly(source) { renamed(source, into = destination) }

                placed.errorOrNull() shouldBe FileError.AccessDenied
                Files.exists(destination.resolve(TARGET), LinkOption.NOFOLLOW_LINKS) shouldBe false
                Files.readSymbolicLink(source.resolve(ENTRY)) shouldBe Path.of(POINTED)
            }
        }
    }

    context("any entry where the file system is not POSIX") {
        test("is moved in place and never replaces an existing target").config(enabledIf = { !isPosix }) {
            local.scratch { directory ->
                val path = directory.path.toNioPath()
                Files.writeString(path.resolve(ENTRY), MOVED)
                Files.writeString(path.resolve(TARGET), KEPT)

                val refused = renamed(path)
                Files.delete(path.resolve(TARGET))
                Files.createDirectory(path.resolve(INNER))
                val placed = renamed(path)
                val folder = renamed(path, name = INNER)

                refused.errorOrNull() shouldBe FileError.AlreadyExists
                placed.errorOrNull() shouldBe null
                folder.errorOrNull() shouldBe FileError.AlreadyExists
                Files.readString(path.resolve(TARGET)) shouldBe MOVED
                Files.isDirectory(path.resolve(INNER)) shouldBe true
            }
        }
    }
})
