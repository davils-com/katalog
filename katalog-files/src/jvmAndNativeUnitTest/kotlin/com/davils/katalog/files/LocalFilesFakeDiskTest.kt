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

import com.davils.katalog.files.internal.disk.Alteration
import com.davils.katalog.files.internal.disk.FakeBackend
import com.davils.katalog.files.internal.disk.FakeDirectory
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.altered
import com.davils.katalog.files.internal.disk.attributesOf
import com.davils.katalog.files.internal.disk.failed
import com.davils.katalog.files.internal.disk.map
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val UNPARSABLE: String = "a\u0000b"
private const val LONG_AFFIX_LENGTH: Int = FilesLimits.MAX_TEMPORARY_AFFIX_LENGTH + 1
private val ROOT: FilePath = FilePath.parse("/", PathStyle.Posix)
private val LINK: FilePath = FilePath.parse("/data/link", PathStyle.Posix)

private val withoutKeys: Alteration = Alteration(
    attributes = { _, found -> found.map { attributes -> attributes.altered(key = null) } },
)

private val refused: Alteration = Alteration(attributes = { _, _ -> FileError.AccessDenied.failed() })

class LocalFilesFakeDiskTest : FunSpec({
    val files = files()

    fun posixFiles(directory: FakeDirectory = FakeDirectory()): LocalFiles =
        LocalFiles(configuration = files.configuration, backend = FakeBackend(PathStyle.Posix, directory))

    context("comparing files") {
        test("never takes two files without keys for the same") {
            files.scratch { directory ->
                val first = file(directory.resolve("a"))
                val second = file(directory.resolve("b"))

                val disk = altered(withoutKeys)

                disk.isSameFile(first, second).getOrThrow() shouldBe false
            }
        }
    }

    context("asking for an entry") {
        test("passes on a refusal other than a missing entry") {
            files.scratch { directory ->
                val path = file(directory.resolve("a"))

                altered(refused).exists(path) shouldFailWith FileError.AccessDenied
            }
        }

        test("takes the root for not hidden") {
            val disk = posixFiles()

            disk.isHidden(ROOT).getOrThrow() shouldBe false
        }
    }

    context("changing permissions") {
        test("refuses an entry without permissions") {
            val directory = FakeDirectory(found = Raw.Ok(attributesOf(permissions = null)))

            posixFiles(directory).setExecutable(LINK, isEnabled = true) shouldFailWith FileError.Unsupported
        }
    }

    context("reading links") {
        test("refuses a target that is no path") {
            val disk = posixFiles(FakeDirectory(link = Raw.Ok(UNPARSABLE)))
            val secure = disk.openSecureDirectory(ROOT).getOrThrow()

            disk.readSymbolicLink(LINK) shouldFailWith FileError.InvalidPath
            secure.readSymbolicLink(FilePath.parse("link", PathStyle.Posix)) shouldFailWith FileError.InvalidPath
            secure.close()
        }
    }

    context("making temporary entries") {
        test("passes on a missing temporary directory") {
            val disk = posixFiles()

            disk.withTemporaryDirectory { true } shouldFailWith FileError.AccessDenied
            disk.createTempFile() shouldFailWith FileError.AccessDenied
            disk.createTempDirectory() shouldFailWith FileError.AccessDenied
        }

        test("refuses an affix beyond its limit") {
            val long = "a".repeat(LONG_AFFIX_LENGTH)

            posixFiles().createTempFile(directory = ROOT, prefix = long) shouldFailWith FileError.InvalidPath
        }
    }
})
