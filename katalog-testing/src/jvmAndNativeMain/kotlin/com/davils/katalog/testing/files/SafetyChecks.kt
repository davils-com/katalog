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

package com.davils.katalog.testing.files

import com.davils.katalog.files.FileError
import com.davils.katalog.files.OpenOptions
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.create
import com.davils.katalog.files.info
import com.davils.katalog.files.infoOrNull
import com.davils.katalog.files.permissions
import com.davils.katalog.files.readText
import com.davils.katalog.files.write
import com.davils.katalog.testing.FilesScratch
import com.davils.katalog.testing.ProviderCheck
import com.davils.katalog.testing.contract.Expect

private const val GROUP: String = "files"
private const val FILE: String = "a.txt"
private const val HELLO: String = "hello"
private const val OWNER_ONLY_FILE: Int = 0x180
private const val OWNER_ONLY_DIRECTORY: Int = 0x1C0

private val options: OpenOptions.() -> Unit = {
    read()
    write()
}

internal class SafetyChecks(private val scratch: FilesScratch) {
    fun checks(): List<ProviderCheck> = listOf(confined(), unlinked(), locked(), owned(), explained())

    private fun confined(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "refuses to climb out of a confined directory") {
            scratch.within { directory ->
                val root = directory.directory("root")
                val escaped = directory.file(FILE)
                root.create()

                root.confined { confined ->
                    FilesExpect.failure(FileError.ConfinementBreach, "a parent name") {
                        confined.file("../$FILE").write(HELLO)
                    }
                    FilesExpect.failure(FileError.ConfinementBreach, "an absolute path") {
                        confined.file(escaped.path.toString()).write(HELLO)
                    }
                }
                Expect.equal(actual = escaped.infoOrNull(), expected = null, what = "the escaped file")
            }
        }

    private fun unlinked(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "never follows a symbolic link inside a confined directory") {
            scratch.within { directory ->
                val outside = directory.directory("outside")
                val root = directory.directory("root")
                outside.create()
                root.create()
                outside.file(FILE).write(HELLO)
                val isLinking = directory.disk.style == PathStyle.Posix

                FilesExpect.onlyIf(isLinking) {
                    root.link("link").create(outside.path)
                    root.confined { confined ->
                        FilesExpect.failure(FileError.LinkLoop, "a link on the way") {
                            confined.file("link/$FILE").readText()
                        }
                    }
                }
            }
        }

    private fun locked(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "excludes a second lock of a file until the first is released") {
            scratch.within { directory ->
                val file = directory.file(FILE)
                file.write(HELLO)

                file.open(options).use { first ->
                    file.open(options).use { second ->
                        first.tryLock().use { held ->
                            val isRefused = second.tryLock().use { other -> other == null }
                            Expect.isTrue(held != null, "the first lock should be taken")
                            Expect.isTrue(isRefused, "a second lock should be refused while the first is held")
                        }
                        val isFree = second.tryLock().use { next -> next != null }
                        Expect.isTrue(isFree, "the lock should be free once released")
                    }
                }
            }
        }

    private fun owned(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "creates files and directories for their owner only where asked") {
            scratch.within { directory ->
                val file = directory.file(FILE)
                val owned = directory.directory("owned")
                file.write(HELLO) { ownerOnly() }
                owned.create { ownerOnly() }
                val isPosix = directory.disk.capabilities.hasPosixAttributes

                FilesExpect.onlyIf(isPosix) {
                    val fileMode = file.info().permissions
                    val directoryMode = owned.info().permissions
                    Expect.equal(actual = fileMode, expected = permissions(OWNER_ONLY_FILE), what = "the file mode")
                    Expect.equal(
                        actual = directoryMode,
                        expected = permissions(OWNER_ONLY_DIRECTORY),
                        what = "the directory mode",
                    )
                }
            }
        }

    private fun explained(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "names the error, the path and a remedy of a failure") {
            scratch.within { directory ->
                val missing = directory.file(FILE)

                val failure = FilesExpect.failure(FileError.NotFound, "reading a missing file") { missing.readText() }

                Expect.isTrue(failure.remedy.isNotBlank(), "the failure should name a remedy")
                Expect.equal(actual = failure.path, expected = missing.path, what = "the path of the failure")
            }
        }
}
