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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.internal.disk.ReparsePoints
import com.davils.katalog.files.internal.windows.fixture.NtBytes
import com.davils.katalog.files.internal.windows.fixture.ok
import com.davils.katalog.files.internal.windows.fixture.shouldFailWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.az
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val FLAGS: Int = 16
private const val MAX_NAME: Int = 32
private val LONG_RELATIVE: String = List(NtConstants.REPARSE_SIZE / 2) { "ab" }.joinToString(separator = "\\")

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

class NtLinkRecordTest : FunSpec({
    context("encoding links") {
        test("marks a target without a root as relative") {
            val record = NtLinkRecord.of(windows("..\\a.txt")).ok()

            NtBytes.getInt(record, 0) shouldBe NtConstants.TAG_SYMLINK
            NtBytes.getInt(record, FLAGS) shouldBe NtConstants.SYMLINK_FLAG_RELATIVE
            ReparsePoints.target(record, record.size).ok() shouldBe "..\\a.txt"
        }

        test("writes an absolute target with the prefix of the object manager") {
            val record = NtLinkRecord.of(windows("C:\\data")).ok()

            NtBytes.getInt(record, FLAGS) shouldBe 0
            ReparsePoints.target(record, record.size).ok() shouldBe "C:\\data"
        }

        test("refuses a rooted target without a drive, an empty one and one beyond the record") {
            NtLinkRecord.of(windows("\\data")) shouldFailWith FileError.InvalidPath
            NtLinkRecord.of(windows("C:data")) shouldFailWith FileError.InvalidPath
            NtLinkRecord.of(windows("")) shouldFailWith FileError.InvalidPath
            NtLinkRecord.of(windows(LONG_RELATIVE)) shouldFailWith FileError.InvalidPath
            NtLinkRecord.encoded("a".repeat(NtConstants.REPARSE_SIZE / 2), isRelative = true) shouldBe null
        }

        test("reads back every relative target it writes") {
            checkAll(Arb.string(minSize = 1, maxSize = MAX_NAME, codepoints = Codepoint.az())) { name ->
                val record = checkNotNull(NtLinkRecord.encoded(name, isRelative = true))

                ReparsePoints.target(record, record.size).ok() shouldBe name
            }
        }
    }
})
