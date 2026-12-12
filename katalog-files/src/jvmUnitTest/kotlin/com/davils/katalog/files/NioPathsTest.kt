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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.FileSystems
import java.nio.file.Path

private const val WINDOWS_SEPARATOR: String = "\\"

private val nioStyle: PathStyle = when (FileSystems.getDefault().separator == WINDOWS_SEPARATOR) {
    true -> PathStyle.Windows
    false -> PathStyle.Posix
}

private val otherStyle: PathStyle = when (nioStyle) {
    PathStyle.Posix -> PathStyle.Windows
    PathStyle.Windows -> PathStyle.Posix
}

class NioPathsTest : FunSpec({
    context("converting to java.nio") {
        test("gives the path of the default file system") {
            val path = FilePath.parse("a/../b", nioStyle)

            path.toNioPath() shouldBe Path.of("a", "..", "b")
            Path.of("a", "b").toFilePath() shouldBe FilePath.parse("a/b", nioStyle)
            Path.of("").toFilePath().isEmpty shouldBe true
        }

        test("refuses a path of another style") {
            shouldThrow<IllegalArgumentException> { FilePath.parse("a", otherStyle).toNioPath() }
        }

        test("round trips an absolute path") {
            val absolute = Path.of("").toAbsolutePath()
            val path = absolute.toFilePath()

            path.toNioPath() shouldBe absolute
            path.isAbsolute shouldBe true
        }
    }
})
