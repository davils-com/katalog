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
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val ROOT_URI: String = "file:///"
private const val RELATIVE_URI: String = "file:a"

private fun posix(text: String): FilePath = FilePath.parse(text, PathStyle.Posix)

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

private fun posixUri(uri: String): FilePath? = FilePath.fromUriOrNull(uri, PathStyle.Posix)

private fun windowsUri(uri: String): FilePath? = FilePath.fromUriOrNull(uri, PathStyle.Windows)

class FilePathUriTest : FunSpec({
    context("writing a URI") {
        test("writes a POSIX path with three slashes and escapes every other byte") {
            posix("/home/ada/a b.txt").toUri() shouldBe "file:///home/ada/a%20b.txt"
            posix("/").toUri() shouldBe ROOT_URI
            posix("/\u00E9/#?%").toUri() shouldBe "file:///%C3%A9/%23%3F%25"
        }

        test("escapes the names of the current and the parent directory completely") {
            posix("/a/./../b").toUri() shouldBe "file:///a/%2E/%2E%2E/b"
        }

        test("writes a drive and a share of Windows") {
            windows("""C:\Users\Ada""").toUri() shouldBe "file:///C:/Users/Ada"
            windows("""C:\""").toUri() shouldBe "file:///C:/"
            windows("""\\server\share\a""").toUri() shouldBe "file://server/share/a"
            windows("""\\s v\share""").toUri() shouldBe "file://s%20v/share/"
        }

        test("refuses a path that is not absolute") {
            shouldThrow<IllegalStateException> { posix("a").toUri() }
            shouldThrow<IllegalStateException> { windows("C:a").toUri() }
            shouldThrow<IllegalStateException> { windows("""\a""").toUri() }
        }
    }

    context("reading a URI") {
        test("reads a POSIX path with or without an authority") {
            posixUri("file:///home/ada/a%20b.txt") shouldBe posix("/home/ada/a b.txt")
            posixUri("file:/home/ada") shouldBe posix("/home/ada")
            posixUri("FILE://localhost/home") shouldBe posix("/home")
            posixUri("file://") shouldBe posix("/")
            posixUri("file:///%c3%a9") shouldBe posix("/\u00E9")
            posixUri("file:///a!$&'()*+,;=:@b") shouldBe posix("/a!$&'()*+,;=:@b")
        }

        test("reads a drive and a share of Windows") {
            windowsUri("file:///c:/Users/Ada") shouldBe windows("""C:\Users\Ada""")
            windowsUri("file://localhost/C:/") shouldBe windows("""C:\""")
            windowsUri("file://server/share/a") shouldBe windows("""\\server\share\a""")
        }

        test("refuses what is no file URI of an absolute path") {
            posixUri("http:///a").shouldBeNull()
            posixUri(RELATIVE_URI).shouldBeNull()
            posixUri("file://host/a").shouldBeNull()
            posixUri("file:///a?b").shouldBeNull()
            posixUri("file:///a#b").shouldBeNull()
            posixUri("file:///a%2").shouldBeNull()
            posixUri("file:///a%zz").shouldBeNull()
            posixUri("file:///a%G0").shouldBeNull()
            posixUri("file:///a b").shouldBeNull()
            posixUri("file:///\u00E9").shouldBeNull()
            posixUri("file:///%FF").shouldBeNull()
            posixUri("file:///a%00b").shouldBeNull()
            posixUri("file:///a%2Fb").shouldBeNull()
            posixUri("file://%FF/a").shouldBeNull()
            windowsUri("file:///Users").shouldBeNull()
            windowsUri("file:///C:x/a").shouldBeNull()
            windowsUri("file:///C:/a%5Cb").shouldBeNull()
            windowsUri("file://server/").shouldBeNull()
            windowsUri("file://server/CON").shouldBeNull()
            windowsUri("file:///C:/a%3Cb").shouldBeNull()
        }

        test("refuses a URI longer than the limit") {
            val uri = ROOT_URI + "a".repeat(FileLimits.MAX_URI_LENGTH)

            posixUri(uri).shouldBeNull()
        }

        test("refuses a URI that decodes to a path longer than the limit") {
            val uri = ROOT_URI + "a/".repeat(FileLimits.MAX_PATH_LENGTH / 2 + 1)

            posixUri(uri).shouldBeNull()
        }

        test("throws with the problem") {
            val failure = shouldThrow<IllegalArgumentException> { FilePath.fromUri(RELATIVE_URI, PathStyle.Posix) }

            failure.message shouldContain "InvalidUri"
            FilePath.fromUri("file:///a", PathStyle.Posix) shouldBe posix("/a")
        }

        test("reads in the style of the running program by default") {
            val path = FilePath.fromUri(FilePath.parse(rootOf(PathStyle.current)).toUri())

            path.isAbsolute shouldBe true
            FilePath.fromUriOrNull(RELATIVE_URI).shouldBeNull()
        }
    }
})

private fun rootOf(style: PathStyle): String = when (style) {
    PathStyle.Posix -> "/a"
    PathStyle.Windows -> """C:\a"""
}
