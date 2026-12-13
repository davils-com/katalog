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
import com.davils.katalog.files.internal.disk.altered
import com.davils.katalog.files.internal.disk.failed
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val FILE_NAME: String = "a.txt"

private val unsupported: Alteration = Alteration(sync = { FileError.Unsupported.failed() })
private val broken: Alteration = Alteration(sync = { FileError.Failed.failed() })

class DirectorySyncTest : FunSpec({
    onEveryBackend { disk ->
        context("flushing a directory") {
            test("flushes a directory and its entries, also inside a confined block") {
                disk.scratch { directory ->
                    directory.written(FILE_NAME)

                    directory.sync()
                    directory.confined { confined -> confined.sync() }

                    directory.file(FILE_NAME).exists() shouldBe true
                }
            }

            test("refuses a missing directory and a file") {
                disk.scratch { directory ->
                    val file = directory.written(FILE_NAME)

                    failing(FileError.NotFound) { directory.directory("missing").sync() }.operation shouldBe
                        FileOperation.Write
                    failing(FileError.NotDirectory) { directory.directory(file.name).sync() }
                }
            }
        }
    }

    context("a file store that cannot flush a directory") {
        test("is left as it is, while another failure is reported") {
            disk().scratch { directory ->
                val unsupporting = altered(unsupported).directory(directory.path)
                val breaking = altered(broken).directory(directory.path)

                unsupporting.sync()
                failing(FileError.Failed) { breaking.sync() }
            }
        }
    }
})
