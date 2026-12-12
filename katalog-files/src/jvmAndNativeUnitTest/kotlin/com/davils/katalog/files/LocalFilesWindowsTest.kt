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

import com.davils.katalog.files.internal.disk.DirectoryHandle
import com.davils.katalog.files.internal.disk.FakeBackend
import com.davils.katalog.files.internal.disk.FakeDirectory
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.attributesOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private val FILE: FilePath = FilePath.parse("C:\\data\\a.txt", PathStyle.Windows)

class LocalFilesWindowsTest : FunSpec({
    val configuration = files().configuration

    fun windowsFiles(directory: DirectoryHandle): LocalFiles =
        LocalFiles(configuration = configuration, backend = FakeBackend(PathStyle.Windows, directory))

    fun withDos(attributes: Set<DosAttribute>?): LocalFiles =
        windowsFiles(FakeDirectory(found = Raw.Ok(attributesOf(dosAttributes = attributes))))

    context("hiding") {
        test("reads the hidden attribute of DOS") {
            val hidden = withDos(setOf(DosAttribute.Hidden))
            val readOnly = withDos(setOf(DosAttribute.ReadOnly))
            val bare = withDos(null)

            hidden.isHidden(FILE).getOrThrow() shouldBe true
            readOnly.isHidden(FILE).getOrThrow() shouldBe false
            bare.isHidden(FILE).getOrThrow() shouldBe false
        }

        test("passes on a failure to read the attributes") {
            windowsFiles(FakeDirectory()).isHidden(FILE) shouldFailWith FileError.NotFound
        }
    }

    context("making writable") {
        test("clears and sets the read-only attribute of DOS") {
            val directory = FakeDirectory()
            val windows = windowsFiles(directory)

            windows.setWritable(FILE, isEnabled = true).getOrThrow()
            windows.setReadOnly(FILE).getOrThrow()

            directory.dosChanges shouldContainExactly listOf(
                DosAttribute.ReadOnly to false,
                DosAttribute.ReadOnly to true,
            )
        }
    }
})
