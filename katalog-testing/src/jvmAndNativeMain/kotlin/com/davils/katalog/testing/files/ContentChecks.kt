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
import com.davils.katalog.files.create
import com.davils.katalog.files.delete
import com.davils.katalog.files.deleteIfExists
import com.davils.katalog.files.info
import com.davils.katalog.files.infoOrNull
import com.davils.katalog.files.list
import com.davils.katalog.files.readBytes
import com.davils.katalog.files.readText
import com.davils.katalog.files.walk
import com.davils.katalog.files.write
import com.davils.katalog.testing.FilesScratch
import com.davils.katalog.testing.ProviderCheck
import com.davils.katalog.testing.contract.Expect
import kotlinx.coroutines.flow.toList

private const val GROUP: String = "files"
private const val FILE: String = "a.txt"
private const val OTHER: String = "b.txt"
private const val HELLO: String = "hello"
private const val WORLD: String = " world"

internal class ContentChecks(private val scratch: FilesScratch) {
    fun checks(): List<ProviderCheck> = listOf(written(), replaced(), created(), deleted(), copied(), walked())

    private fun written(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "writes, reads and appends text and bytes") {
            scratch.within { directory ->
                val file = directory.file(FILE)
                file.write(HELLO)
                file.open { append() }.use { channel -> channel.write(at = 0, from = WORLD.encodeToByteArray()) }

                Expect.equal(actual = file.readText(), expected = HELLO + WORLD, what = "the text")
                Expect.equal(actual = file.readBytes().size, expected = HELLO.length + WORLD.length, what = "the size")
            }
        }

    private fun replaced(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "replaces a file atomically and leaves no staged file behind") {
            scratch.within { directory ->
                val file = directory.file(FILE)
                file.write(HELLO)
                file.write(WORLD)

                val names = directory.list().map { entry -> entry.name }
                Expect.equal(actual = file.readText(), expected = WORLD, what = "the replaced text")
                Expect.equal(actual = names, expected = listOf(FILE), what = "the entries")
            }
        }

    private fun created(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "creates directories with their parents and a new file only once") {
            scratch.within { directory ->
                val nested = directory.directory("x/y")
                nested.create()
                val file = nested.file(FILE)
                file.open { createNew() }.close()

                Expect.isTrue(nested.info().isDirectory, "the nested directory should exist")
                FilesExpect.failure(FileError.AlreadyExists, "creating an existing file anew") {
                    file.open { createNew() }.close()
                }
            }
        }

    private fun deleted(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "deletes a file and an empty directory but no directory with entries") {
            scratch.within { directory ->
                val full = directory.directory("full")
                val inner = full.file(FILE)
                full.create()
                inner.write(HELLO)

                FilesExpect.failure(FileError.NotEmpty, "deleting a directory with entries") { full.delete() }
                inner.delete()
                full.delete()
                Expect.equal(actual = full.deleteIfExists(), expected = false, what = "deleting a missing directory")
            }
        }

    private fun copied(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "copies and moves a file, replacing an entry only when asked") {
            scratch.within { directory ->
                val file = directory.file(FILE)
                val other = directory.file(OTHER)
                file.write(HELLO)
                file.copyTo(other)

                FilesExpect.failure(FileError.AlreadyExists, "moving onto an existing file") { file.moveTo(other) }
                file.moveTo(other) { overwrite() }
                Expect.equal(actual = other.readText(), expected = HELLO, what = "the moved text")
                Expect.equal(actual = file.infoOrNull(), expected = null, what = "the moved source")
            }
        }

    private fun walked(): ProviderCheck =
        ProviderCheck(group = GROUP, name = "bounds a walk by its depth and refuses a depth beyond the limit") {
            scratch.within { directory ->
                directory.directory("a/b/c").create()
                val limit = directory.disk.configuration.limits.maxWalkDepth

                val walked = directory.walk { maxDepth = 1 }.toList()
                val depths = walked.map { entry -> entry.depth }
                Expect.equal(actual = depths, expected = listOf(0, 1), what = "the depths of a walk one level deep")
                FilesExpect.refused("a walk deeper than the limit") {
                    directory.walk { maxDepth = limit + 1 }.collect { }
                }
            }
        }
}
