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

package com.davils.katalog.testing.contract

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.WriteMode
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.WritableProvider
import com.davils.katalog.testing.ProviderCheck
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val GROUP: String = "writing"
private const val WRITING: String = "the write"
private const val DELETING: String = "the deletion"
private const val CONTENT: String = "the content"
private const val WRITERS: Int = 32
private const val LIMIT: Long = 1L shl 20
private val FRESH: ByteString = "fresh".encodeToByteString()
private val APPENDED: ByteString = (Seed.HELLO + "fresh").encodeToByteString()
private val NEW: RelativePath = RelativePath.parse("new.txt")
private val DEEP: RelativePath = RelativePath.parse("deep/er/file.txt")
private val MANY: RelativePath = RelativePath.parse("many")

internal class WritingChecks(private val subject: ContractSubject) {
    fun checks(): List<ProviderCheck> = buildList {
        addAll(fileChecks())
        addAll(placementChecks())
        addAll(directoryChecks())
    }

    private fun fileChecks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "writes a file that was not there") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(
                    provider.write(path = NEW, chunks = flowOf(FRESH), mode = WriteMode.Replace, maxSize = LIMIT),
                    WRITING,
                )
                Expect.equal(actual = subject.bytesOf(provider, NEW), expected = FRESH, what = CONTENT)
            }
        },
        ProviderCheck(group = GROUP, name = "replaces the content on replace") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(
                    provider.write(path = Seed.A, chunks = flowOf(FRESH), mode = WriteMode.Replace, maxSize = LIMIT),
                    WRITING,
                )
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = FRESH, what = CONTENT)
            }
        },
        ProviderCheck(group = GROUP, name = "appends to the end on append") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(
                    provider.write(path = Seed.A, chunks = flowOf(FRESH), mode = WriteMode.Append, maxSize = LIMIT),
                    WRITING,
                )
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = APPENDED, what = CONTENT)
            }
        },
        ProviderCheck(group = GROUP, name = "refuses create new over an existing file and keeps it") {
            subject.useAs<WritableProvider> { provider ->
                val result = provider.write(
                    path = Seed.A,
                    chunks = flowOf(FRESH),
                    mode = WriteMode.CreateNew,
                    maxSize = LIMIT,
                )
                Expect.failure(result, FileFailure.AlreadyExists, WRITING)
                Expect.equal(actual = subject.bytesOf(provider, Seed.A), expected = Seed.HELLO_BYTES, what = CONTENT)
            }
        },
    )

    private fun placementChecks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "creates the parents of a written file") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(
                    provider.write(path = DEEP, chunks = flowOf(FRESH), mode = WriteMode.CreateNew, maxSize = LIMIT),
                    WRITING,
                )
                val parent = Expect.success(provider.attributes(DEEP.parentOrRoot), "the parent")
                Expect.equal(actual = parent.kind, expected = FileKind.Directory, what = "the kind of the parent")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses to write where a directory is") {
            subject.useAs<WritableProvider> { provider ->
                val expected = FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                Expect.failure(
                    provider.write(path = Seed.ONE, chunks = flowOf(FRESH), mode = WriteMode.Replace, maxSize = LIMIT),
                    expected,
                    WRITING,
                )
            }
        },
        ProviderCheck(group = GROUP, name = "writes an empty file from no chunks") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(
                    provider.write(path = NEW, chunks = flowOf(), mode = WriteMode.Replace, maxSize = LIMIT),
                    WRITING,
                )
                Expect.equal(
                    actual = subject.chunksOf(provider, NEW),
                    expected = emptyList(),
                    what = "the chunks of an empty file",
                )
            }
        },
        ProviderCheck(group = GROUP, name = "lands every one of many concurrent writers") {
            subject.useAs<WritableProvider> { provider ->
                coroutineScope {
                    repeat(WRITERS) { index ->
                        launch {
                            val target = MANY.child("file$index.txt")
                            Expect.success(
                                provider.write(
                                    path = target,
                                    chunks = flowOf(FRESH),
                                    mode = WriteMode.CreateNew,
                                    maxSize = LIMIT,
                                ),
                                WRITING,
                            )
                        }
                    }
                }
                Expect.equal(
                    actual = Expect.success(provider.list(MANY), "the listing").size,
                    expected = WRITERS,
                    what = "the landed files",
                )
            }
        },
    )

    private fun directoryChecks(): List<ProviderCheck> = listOf(
        ProviderCheck(group = GROUP, name = "creates a directory and its parents") {
            subject.useAs<WritableProvider> { provider ->
                val attributes = Expect.success(provider.createDirectory(DEEP), "creating a directory")
                Expect.equal(actual = attributes.kind, expected = FileKind.Directory, what = "the kind")
            }
        },
        ProviderCheck(group = GROUP, name = "accepts a directory that already exists") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(provider.createDirectory(Seed.ONE), "creating an existing directory")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses a directory where a file is") {
            subject.useAs<WritableProvider> { provider ->
                val expected = FileFailure.WrongKind(expected = FileKind.Directory, actual = FileKind.File)
                Expect.failure(provider.createDirectory(Seed.A), expected, "creating over a file")
            }
        },
        ProviderCheck(group = GROUP, name = "removes a file") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(provider.delete(Seed.A), DELETING)
                Expect.failure(provider.attributes(Seed.A), FileFailure.NotFound, "the deleted file")
            }
        },
        ProviderCheck(group = GROUP, name = "refuses a directory that is not empty") {
            subject.useAs<WritableProvider> { provider ->
                Expect.failure(provider.delete(Seed.ONE), FileFailure.NotEmpty, DELETING)
            }
        },
        ProviderCheck(group = GROUP, name = "removes an empty directory") {
            subject.useAs<WritableProvider> { provider ->
                Expect.success(provider.delete(Seed.EMPTY_DIRECTORY), DELETING)
            }
        },
        ProviderCheck(group = GROUP, name = "reports not found when deleting a missing path") {
            subject.useAs<WritableProvider> { provider ->
                Expect.failure(provider.delete(Seed.MISSING), FileFailure.NotFound, DELETING)
            }
        },
    )
}
