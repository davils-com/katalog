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

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileKind
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.files.info
import com.davils.katalog.local.fixture.HELLO
import com.davils.katalog.local.fixture.NOTES
import com.davils.katalog.local.fixture.failureOf
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.valueOf
import com.davils.katalog.local.fixture.written
import com.davils.katalog.local.internal.disk.ProviderFailures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.encodeToByteString

private const val OWNER_READ_WRITE: Int = 0x180

private val notes: RelativePath = RelativePath.parse(NOTES)

private const val WORLD: String = " world"
private const val TODAY: String = "logs/today.log"

class LocalProviderAppendTest : FunSpec({
    context("an append channel") {
        test("appends at the end of the file and tracks its size") {
            written { written ->
                val channel = written.provider.openAppend(notes).valueOf()

                channel.append(WORLD.encodeToByteString()).valueOf()
                channel.flush().valueOf()

                channel.size shouldBe HELLO.length + WORLD.length.toLong()
                channel.toString() shouldBe "LocalAppendChannel(size=11, isClosed=false)"
                channel.close().valueOf()
                channel.close().valueOf()
                channel.isClosed shouldBe true
                channel.append(HELLO.encodeToByteString()).failureOf() shouldBe ProviderFailures.closed
                written.content(NOTES) shouldBe "hello world"
            }
        }

        test("creates a missing file with its parents, for its owner only where asked") {
            written(configure = { isOwnerOnly = true }) { written ->
                val channel = written.provider.openAppend(RelativePath.parse(TODAY)).valueOf()

                channel.append(HELLO.encodeToByteString()).valueOf()
                channel.close().valueOf()

                written.content(TODAY) shouldBe HELLO
                if (isPosix) {
                    written.root
                        .file(TODAY)
                        .info()
                        .permissions
                        ?.mode shouldBe OWNER_READ_WRITE
                }
            }
        }

        test("refuses a directory and the root") {
            written { written ->
                written.provider.createDirectory(RelativePath.parse("dir")).valueOf()

                written.provider.openAppend(RelativePath.parse("dir")).failureOf() shouldBe
                    FileFailure.WrongKind(expected = FileKind.File, actual = FileKind.Directory)
                written.provider.openAppend(RelativePath.EMPTY).failureOf() shouldBe
                    FileFailure.Unsupported(FileOperation.Write)
            }
        }

        test("is closed with the provider") {
            written { written ->
                val channel = written.provider.openAppend(notes).valueOf()

                written.provider.close()

                channel.isClosed shouldBe true
                channel.append(HELLO.encodeToByteString()).failureOf() shouldBe ProviderFailures.closed
                channel.flush().failureOf() shouldBe ProviderFailures.closed
            }
        }
    }
})
