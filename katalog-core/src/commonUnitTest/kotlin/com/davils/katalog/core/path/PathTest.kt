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

package com.davils.katalog.core.path

import com.davils.katalog.core.fixture.adversarialText
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.checkAll

private const val README: String = "memory://docs/readme.md"
private const val ARCHIVE: String = "data://bundle.zip!/inner/readme.md"
private const val DRIVE: String = "file:///C:/Users/Ada"
private const val SHARE: String = "file:////server/share/folder"
private const val USERS: String = """C:\Users\Ada"""

private const val LONG_NAMES: Int = 32

private const val A_X: String = "a://x"
private const val DATA_BUNDLE_ZIP: String = "data://bundle.zip"
private const val BUNDLE_ROOT: String = "data://bundle.zip!/"
private const val FILE_C: String = "file:///C:"
private const val MEMORY: String = "memory"
private const val README_MD: String = "readme.md"

class PathTest : FunSpec({
    context("parsing") {
        test("reads a scheme and the names below the root") {
            val path = Path.parse(README)
            path.scheme shouldBe Scheme.of(MEMORY)
            path.segments shouldBe listOf("docs", README_MD)
            path.toString() shouldBe README
            Path.parse("Memory:///docs/./readme.md") shouldBe path
            Path.parse("memory://").isRoot shouldBe true
        }

        test("reads the layers of archives") {
            val path = Path.parse(ARCHIVE)
            path.layers.size shouldBe 2
            path.isArchiveEntry shouldBe true
            path.archiveNesting shouldBe 1
            path.archiveHost shouldBe Path.parse(DATA_BUNDLE_ZIP)
            path.innermost.toString() shouldBe "inner/readme.md"
            path.outer.toString() shouldBe "bundle.zip"
            Path.parse(BUNDLE_ROOT).innermost.isEmpty shouldBe true
        }

        test("names every problem") {
            Path.problemOf("") shouldBe PathProblem.Empty
            Path.problemOf("docs/readme.md") shouldBe PathProblem.MissingScheme
            Path.problemOf("://x") shouldBe PathProblem.MissingScheme
            Path.problemOf("1x://a") shouldBe PathProblem.InvalidScheme
            Path.problemOf("memory://..") shouldBe PathProblem.EscapesRoot
            Path.problemOf("memory://!/x") shouldBe PathProblem.EmptyLayer
            Path.problemOf("memory://a\u0000") shouldBe PathProblem.InvalidCharacter
            Path.problemOf("m://" + "a".repeat(FileSystemLimits.MAX_PATH_LENGTH)) shouldBe PathProblem.TooLong
            Path.parseOrNull("nonsense") shouldBe null
            shouldThrow<IllegalArgumentException> { Path.parse("bad\u0000") }.message shouldContain "\\u{0000}"
        }

        test("accepts the most layers and refuses one more") {
            val layers = List(FileSystemLimits.MAX_LAYERS) { "a" }.joinToString("!/")
            Path.problemOf("m://$layers") shouldBe null
            Path.problemOf("m://$layers!/a") shouldBe PathProblem.TooManyLayers
        }

        test("accepts the most names over all layers and refuses one more") {
            val names = List(FileSystemLimits.MAX_DEPTH / 2) { "a" }.joinToString("/")
            Path.problemOf("m://$names!/$names") shouldBe null
            Path.problemOf("m://$names!/$names/b") shouldBe PathProblem.TooDeep
        }

        test("never throws anything but a refusal and reads back what it writes") {
            checkAll(adversarialText) { text ->
                val parsed = Path.parseOrNull("m://$text")
                parsed?.let { path -> Path.parse(path.toString()) shouldBe path }
                val file = Path.parseOrNull("file://$text")
                file?.let { path -> Path.parse(path.toString()) shouldBe path }
            }
        }
    }

    context("the scheme file") {
        test("keeps a POSIX root") {
            val path = Path.parse("file:///home/ada")
            path.segments shouldBe listOf("home", "ada")
            path.toHostPath() shouldBe HostPath.parse("/home/ada", PathStyle.Posix)
            Path.parse("file://localhost/home").toString() shouldBe "file:///home"
            Path.parse("file://").toString() shouldBe "file:///"
        }

        test("keeps a drive in upper case and never climbs above it") {
            val path = Path.parse("file:///c:/Users/Ada")
            path.toString() shouldBe DRIVE
            path.toHostPath() shouldBe HostPath.parse(USERS, PathStyle.Windows)
            path.resolve("../..").toString() shouldBe FILE_C
            path.resolveOrNull("../../..") shouldBe null
            Path.parse(FILE_C).isRoot shouldBe true
            Path.parse(FILE_C).parent shouldBe null
            Path.parse(FILE_C).name shouldBe null
        }

        test("keeps a share") {
            val path = Path.parse(SHARE)
            path.toString() shouldBe SHARE
            path.toHostPath() shouldBe HostPath.parse("""\\server\share\folder""", PathStyle.Windows)
            Path.parse("file://server/share/folder") shouldBe path
            Path.problemOf("file:////server") shouldBe PathProblem.InvalidRoot
            Path.problemOf("file:////ser<ver/share") shouldBe PathProblem.InvalidRoot
        }

        test("refuses a POSIX name that would read as a root") {
            Path.problemOf("file:///a/../C:") shouldBe PathProblem.InvalidRoot
            Path.fileOrNull(HostPath.parse("/C:", PathStyle.Posix)) shouldBe null
            shouldThrow<IllegalArgumentException> { Path.file(HostPath.parse("/c:/x", PathStyle.Posix)) }
            shouldThrow<IllegalArgumentException> { Path.of(Scheme.FILE, RelativePath.of("c:")) }
        }

        test("converts host paths in both directions") {
            val posix = HostPath.parse("/home/ada", PathStyle.Posix)
            val drive = HostPath.parse(USERS, PathStyle.Windows)
            val share = HostPath.parse("""\\server\share\x""", PathStyle.Windows)
            listOf(posix, drive, share).forEach { host -> Path.file(host).toHostPath() shouldBe host }
            Path.file(drive).toString() shouldBe DRIVE
            Path.parse(README).toHostPath() shouldBe null
            Path.parse("file:///a.zip!/b").toHostPath() shouldBe null
            Path.parse("file:///C:/con").toHostPath() shouldBe null
        }
    }

    context("navigating") {
        test("knows its name, extension and parent") {
            val path = Path.parse(README)
            path.name shouldBe README_MD
            path.extension shouldBe "md"
            path.nameWithoutExtension shouldBe "readme"
            path.parent shouldBe Path.parse("memory://docs")
            path.depth shouldBe 2
            Path.parse("memory://.hidden").extension shouldBe null
            Path.parse("memory://trailing.").extension shouldBe null
            Path.parse("memory://plain").nameWithoutExtension shouldBe "plain"
            Path.root(Scheme.of(MEMORY)).extension shouldBe null
            Path.root(Scheme.of(MEMORY)).nameWithoutExtension shouldBe null
            Path.parse(BUNDLE_ROOT).parent shouldBe Path.parse(DATA_BUNDLE_ZIP)
            Path.parse(ARCHIVE).parent shouldBe Path.parse("data://bundle.zip!/inner")
        }

        test("resolves, adds children and siblings") {
            val docs = Path.parse("memory://docs")
            docs.resolve(README_MD).toString() shouldBe README
            docs.resolve(RelativePath.parse(README_MD)).toString() shouldBe README
            docs.child(README_MD).toString() shouldBe README
            Path.parse(README).sibling("other.md") shouldBe Path.parse("memory://docs/other.md")
            Path.root(Scheme.of(MEMORY)).sibling("x") shouldBe null
            shouldThrow<IllegalArgumentException> { docs.resolve("../..") }
            Path.of(Scheme.of(MEMORY), RelativePath.parse("docs")) shouldBe docs
        }

        test("opens the root of an archive") {
            val bundle = Path.parse(DATA_BUNDLE_ZIP)
            bundle.archiveRoot().toString() shouldBe BUNDLE_ROOT
            shouldThrow<IllegalArgumentException> { Path.root(Scheme.of("data")).archiveRoot() }
            val deepest = List(FileSystemLimits.MAX_LAYERS) { "a" }.joinToString("!/")
            shouldThrow<IllegalArgumentException> { Path.parse("m://$deepest").archiveRoot() }
        }

        test("relates paths across layers") {
            val archive = Path.parse(ARCHIVE)
            archive.startsWith(Path.parse("data://bundle.zip!/inner")) shouldBe true
            archive.startsWith(Path.parse(DATA_BUNDLE_ZIP)) shouldBe true
            archive.startsWith(Path.parse("memory://bundle.zip")) shouldBe false
            Path.parse("data://a").startsWith(archive) shouldBe false
            archive.relativeTo(Path.parse(BUNDLE_ROOT)) shouldBe RelativePath.parse("inner/readme.md")
            archive.relativeTo(Path.parse(DATA_BUNDLE_ZIP)) shouldBe null
        }

        test("orders paths by scheme and layers") {
            (Path.parse(A_X) < Path.parse("b://a")) shouldBe true
            (Path.parse(A_X) < Path.parse("a://x!/y")) shouldBe true
            (Path.parse("a://x!/b") > Path.parse("a://x!/a")) shouldBe true
            Path.parse(A_X).compareTo(Path.parse(A_X)) shouldBe 0
            Path.parse(A_X).hashCode() shouldBe Path.parse("A://x").hashCode()
        }
    }

    context("the bounds of a path") {
        test("relate only paths with the same outer layers") {
            Path.parse("data://a.zip!/x").startsWith(Path.parse("data://b.zip!/x")) shouldBe false
            Path.parse("data://a.zip!/x").startsWith(Path.parse("data://a.zip!/y")) shouldBe false
            Path.parse("data://a/b").relativeTo(Path.parse("data://c")) shouldBe null
        }

        test("refuse a path past the longest text") {
            val names = List(LONG_NAMES) { "a".repeat(FileSystemLimits.MAX_NAME_LENGTH - 1) }
            val relative = RelativePath.of(names)
            shouldThrow<IllegalArgumentException> { Path.of(Scheme.of("m"), relative) }
            val root = Path.root(Scheme.of("m"))
            shouldThrow<IllegalArgumentException> { names.fold(root) { path, name -> path.child(name) } }
        }

        test("refuse a file path whose first name only looks like a root") {
            shouldThrow<IllegalArgumentException> { Path.of(Scheme.FILE, RelativePath.parse("c:/x")) }
            Path.of(Scheme.FILE, RelativePath.parse("C:/x")).toString() shouldBe "file:///C:/x"
        }
    }
})
