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

import com.davils.katalog.core.file.FileResult
import com.davils.katalog.core.fileSystem
import com.davils.katalog.core.path.Path
import com.davils.katalog.core.path.Scheme
import com.davils.katalog.core.readText
import com.davils.katalog.core.writeText
import com.davils.katalog.directories.StorageArea
import com.davils.katalog.directories.directories
import com.davils.katalog.directories.toHostPath
import com.davils.katalog.local.internal.fixture.Disks
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.nio.file.Files

private const val TEXT: String = "katalog"

class StorageMountTest : FunSpec({
    context("the storage directories of an application") {
        test("are mounted under their own schemes, created on demand and the runtime directory is owner only") {
            val base = Disks.temporary("katalog-storage")
            val storage = directories {
                application = "katalog-test"
                StorageArea.entries.forEach { area -> override(area, base.resolve(area.identifier).toHostPath()) }
            }
            val files = fileSystem(this) { storage(storage) }
            try {
                StorageArea.entries.forEach { area ->
                    val path = Path.parse("${area.identifier}://notes.txt")
                    files.writeText(path, TEXT).shouldBeInstanceOf<FileResult.Success<*>>()
                    files.readText(path).shouldBeInstanceOf<FileResult.Success<String>>().value shouldBe TEXT
                }
                if (Disks.isPosix) Disks.permissions(base.resolve("runtime/notes.txt")) shouldBe "rw-------"
                Files.readString(base.resolve("config/notes.txt")) shouldBe TEXT
            } finally {
                withContext(NonCancellable) { files.close() }
            }
        }
    }

    context("an arbitrary root") {
        test("is mounted under a scheme of its own") {
            val base = Disks.temporary("katalog-root")
            Files.writeString(base.resolve("readme.md"), TEXT)
            val files = fileSystem(this) {
                mount(Scheme.of("project")) {
                    local { root = base.toHostPath() }
                }
            }
            try {
                files
                    .readText(Path.parse("project://readme.md"))
                    .shouldBeInstanceOf<FileResult.Success<String>>()
                    .value shouldBe TEXT
            } finally {
                withContext(NonCancellable) { files.close() }
            }
        }
    }
})
