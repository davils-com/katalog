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

import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val ADA: String = "/home/ada"
private const val DOCS: String = "docs"
private const val WINDOWS_ADA: String = """C:\Users\Ada"""
private const val SHARE: String = """\\server\share\"""
private const val TWO_BYTE_NAME: Int = 128
private const val HOME: String = "/home"
private const val TEXT_FILE: String = "a.txt"
private const val SHARE_DOCS: String = """\\server\share\docs"""
private const val SHARE_ROOT: String = """\\server\share"""
private const val ON_DRIVE: String = "C:docs"
private const val OTHER_DRIVE: String = "D:docs"
private const val ABC: String = "/a/b/c"
private const val HALF: Int = 2
private const val RESOLVED_NAMES: Int = 162
private const val RESOLVED_NAME_LENGTH: Int = 200

private fun posix(text: String): FilePath = FilePath.parse(text, PathStyle.Posix)

private fun windows(text: String): FilePath = FilePath.parse(text, PathStyle.Windows)

private fun posixProblem(text: String): FilePathProblem? = FilePath.problemOf(text, PathStyle.Posix)

private fun windowsProblem(text: String): FilePathProblem? = FilePath.problemOf(text, PathStyle.Windows)

class FilePathTest : FunSpec({
    context("a POSIX path") {
        test("keeps its root and names") {
            val path = posix("$ADA/$TEXT_FILE")

            path.isAbsolute shouldBe true
            path.names shouldContainExactly listOf("home", "ada", TEXT_FILE)
            path.nameCount shouldBe ABC.count { character -> character == '/' }
            path.rootPath shouldBe posix("/")
            path.name shouldBe TEXT_FILE
            path.fileName shouldBe posix(TEXT_FILE)
            path.toString() shouldBe "$ADA/$TEXT_FILE"
        }

        test("collapses separators but keeps the current and the parent directory") {
            posix("//home//./ada/../b/").toString() shouldBe "/home/./ada/../b"
        }

        test("reads a relative path and the empty path") {
            val relative = posix("docs/a")

            relative.isAbsolute shouldBe false
            relative.rootPath.shouldBeNull()
            posix("").isEmpty shouldBe true
            posix("").toString() shouldBe ""
            relative.isEmpty shouldBe false
            posix("/").isEmpty shouldBe false
        }

        test("admits a line break and a backslash, which the disk may hold") {
            posix("/a\nb/c\\d").names shouldContainExactly listOf("a\nb", "c\\d")
        }

        test("refuses NUL and an unpaired surrogate") {
            posixProblem("/a\u0000b") shouldBe FilePathProblem.InvalidCharacter
            posixProblem("/a\uD800") shouldBe FilePathProblem.InvalidCharacter
            posixProblem("/a\uDC00b") shouldBe FilePathProblem.InvalidCharacter
            posixProblem("/a\uD83D\uDE00").shouldBeNull()
        }

        test("counts the length of a name in UTF-8 bytes") {
            posixProblem("/" + "\u00E9".repeat(TWO_BYTE_NAME - 1)).shouldBeNull()
            posixProblem("/" + "\u00E9".repeat(TWO_BYTE_NAME)) shouldBe FilePathProblem.NameTooLong
        }

        test("refuses a text longer than the limit") {
            val atLimit = "/" + "a/".repeat(FileLimits.MAX_PATH_LENGTH / HALF)

            posixProblem(atLimit).shouldBeNull()
            posixProblem("$atLimit/") shouldBe FilePathProblem.TooLong
        }

        test("admits a Windows name that a POSIX disk can hold") {
            posixProblem("/CON/a:b/trailing. ").shouldBeNull()
        }
    }

    context("a Windows path") {
        test("reads a drive, writes its letter in upper case and reads slashes as separators") {
            val path = windows("c:/Users//Ada/")

            path.toString() shouldBe WINDOWS_ADA
            path.isAbsolute shouldBe true
            path.rootPath?.toString() shouldBe """C:\"""
        }

        test("reads a share") {
            val path = windows(SHARE_DOCS)

            path.toString() shouldBe SHARE_DOCS
            path.rootPath?.toString() shouldBe SHARE
            path.isAbsolute shouldBe true
            windows(SHARE_ROOT).toString() shouldBe SHARE
        }

        test("reads a long path as the same path without the prefix") {
            windows("""\\?\C:\Users\Ada""") shouldBe windows(WINDOWS_ADA)
            windows("""\\?\unc\server\share\docs""") shouldBe windows(SHARE_DOCS)
        }

        test("reads a drive without a directory and a lone backslash as relative") {
            val onDrive = windows(ON_DRIVE)
            val onCurrentDrive = windows("""\docs""")

            onDrive.isAbsolute shouldBe false
            onDrive.toString() shouldBe ON_DRIVE
            onDrive.rootPath?.toString() shouldBe "C:"
            onCurrentDrive.isAbsolute shouldBe false
            onCurrentDrive.toString() shouldBe """\docs"""
        }

        test("refuses the device namespace") {
            windowsProblem("""\\.\PhysicalDrive0""") shouldBe FilePathProblem.DeviceNamespace
            windowsProblem("""\??\C:\a""") shouldBe FilePathProblem.DeviceNamespace
            windowsProblem("""\\?\GLOBALROOT\Device""") shouldBe FilePathProblem.DeviceNamespace
            windowsProblem("""\\?\C:""") shouldBe FilePathProblem.DeviceNamespace
        }

        test("refuses an incomplete share") {
            windowsProblem("""\\server""") shouldBe FilePathProblem.InvalidRoot
            windowsProblem("""\\\share""") shouldBe FilePathProblem.InvalidRoot
            windowsProblem("""\\server\..""") shouldBe FilePathProblem.InvalidRoot
            windowsProblem("""\\..\share""") shouldBe FilePathProblem.InvalidRoot
            windowsProblem("""\\server\sh*re""") shouldBe FilePathProblem.InvalidCharacter
            windowsProblem("""\\CON\share""") shouldBe FilePathProblem.ReservedName
        }

        test("reads no letter outside A to Z as a drive") {
            windowsProblem("\u0131:\\a") shouldBe FilePathProblem.InvalidCharacter
            windowsProblem("\u017F:\\a") shouldBe FilePathProblem.InvalidCharacter
            windowsProblem("1:\\a") shouldBe FilePathProblem.InvalidCharacter
        }

        test("refuses the names Windows reads as another file or a device") {
            windowsProblem("""C:\a<b""") shouldBe FilePathProblem.InvalidCharacter
            windowsProblem("C:\\a\u0001") shouldBe FilePathProblem.InvalidCharacter
            windowsProblem("C:\\a\uD800") shouldBe FilePathProblem.InvalidCharacter
            windowsProblem("""C:\a.""") shouldBe FilePathProblem.TrailingDotOrSpace
            windowsProblem("""C:\a """) shouldBe FilePathProblem.TrailingDotOrSpace
            windowsProblem("""C:\con.txt""") shouldBe FilePathProblem.ReservedName
            windowsProblem("""C:\COM1""") shouldBe FilePathProblem.ReservedName
            windowsProblem("C:\\LPT\u00B2") shouldBe FilePathProblem.ReservedName
            windowsProblem("""C:\CONIN$""") shouldBe FilePathProblem.ReservedName
            windowsProblem("""C:\COM10""").shouldBeNull()
            windowsProblem("""C:\console""").shouldBeNull()
            windowsProblem("""C:\.\..""").shouldBeNull()
        }

        test("counts the length of a name in code units") {
            windowsProblem("C:\\" + "a".repeat(FileLimits.MAX_NAME_LENGTH)).shouldBeNull()
            windowsProblem("C:\\" + "a".repeat(FileLimits.MAX_NAME_LENGTH + 1)) shouldBe FilePathProblem.NameTooLong
        }
    }

    context("a single name") {
        test("is checked against the rules of its style") {
            FilePath.problemOfName("", PathStyle.Posix) shouldBe FilePathProblem.EmptyName
            FilePath.problemOfName("a/b", PathStyle.Posix) shouldBe FilePathProblem.InvalidCharacter
            FilePath.problemOfName("a/b", PathStyle.Windows) shouldBe FilePathProblem.InvalidCharacter
            FilePath.problemOfName("..", PathStyle.Windows).shouldBeNull()
            FilePath.problemOfName("NUL", PathStyle.Posix).shouldBeNull()
        }
    }

    context("parsing") {
        test("throws with an escaped text and returns null for a text that is no path") {
            val failure = shouldThrow<IllegalArgumentException> { windows("C:\\a\u0007<") }

            failure.message shouldContain "InvalidCharacter"
            failure.message shouldNotContain "\u0007"
            FilePath.parseOrNull("C:\\a<", PathStyle.Windows).shouldBeNull()
            FilePath.parseOrNull("C:\\a", PathStyle.Windows) shouldBe windows("""C:\a""")
            FilePath.parseOrNull("a") shouldBe FilePath.parse("a")
        }

        test("joins parts with the separator of the running program") {
            val style = PathStyle.current

            path("a", "b", "c") shouldBe FilePath.parse("a${style.separator}b${style.separator}c", style)
            FilePath.parse("a/b").style shouldBe style
            FilePath.problemOf("a\u0000") shouldBe FilePathProblem.InvalidCharacter
            FilePath.problemOfName("") shouldBe FilePathProblem.EmptyName
        }
    }

    context("the names of a path") {
        test("give a parent up to the root") {
            posix(ADA).parent shouldBe posix(HOME)
            posix(HOME).parent shouldBe posix("/")
            posix("/").parent.shouldBeNull()
            posix("a/b").parent shouldBe posix("a")
            posix("a").parent.shouldBeNull()
            posix("").parent.shouldBeNull()
            windows(ON_DRIVE).parent shouldBe windows("C:")
        }

        test("give no name and no file name for a root") {
            posix("/").name.shouldBeNull()
            posix("/").fileName.shouldBeNull()
            posix("/").names.shouldBeEmpty()
        }

        test("are reached one at a time and as a range") {
            val path = posix(ABC)

            path.name(1) shouldBe posix("b")
            path.subpath(beginIndex = 1, endIndex = path.nameCount) shouldBe posix("b/c")
            shouldThrow<IllegalArgumentException> { path.name(path.nameCount) }
            shouldThrow<IllegalArgumentException> { path.name(-1) }
            shouldThrow<IllegalArgumentException> { path.subpath(beginIndex = 2, endIndex = 2) }
            shouldThrow<IllegalArgumentException> { path.subpath(beginIndex = 0, endIndex = path.nameCount + 1) }
            shouldThrow<IllegalArgumentException> { path.subpath(beginIndex = -1, endIndex = 1) }
        }
    }

    context("starting and ending") {
        test("compare roots and whole names") {
            posix(ADA).startsWith(posix(HOME)) shouldBe true
            posix(ADA).startsWith(HOME) shouldBe true
            posix(ADA).startsWith(posix("/ho")) shouldBe false
            posix(ADA).startsWith(posix("home")) shouldBe false
            posix(HOME).startsWith(posix(ADA)) shouldBe false
            posix(ADA).endsWith(posix("ada")) shouldBe true
            posix(ADA).endsWith("home/ada") shouldBe true
            posix(ADA).endsWith(posix(ADA)) shouldBe true
            posix(ADA).endsWith(posix("/ada")) shouldBe false
            posix(ADA).endsWith(posix("x/home/ada")) shouldBe false
            posix(ADA).endsWith(posix("")) shouldBe false
            posix("").endsWith(posix("")) shouldBe true
        }

        test("compare letter case exactly, also on Windows") {
            windows(WINDOWS_ADA).startsWith(windows("""c:\users""")) shouldBe false
            windows(WINDOWS_ADA).startsWith(windows("""C:\Users""")) shouldBe true
        }

        test("never match a path of another style") {
            posix("a").endsWith(windows("a")) shouldBe false
            posix("/a").startsWith(windows("a")) shouldBe false
        }
    }

    context("normalising") {
        test("drops the current directory and takes back the parent directory") {
            posix("/a/./b/../c").normalized() shouldBe posix("/a/c")
            posix("a/../../b").normalized() shouldBe posix("../b")
            posix("../../a").normalized() shouldBe posix("../../a")
            posix("./.").normalized() shouldBe posix("")
        }

        test("never climbs above a root") {
            posix("/../a").normalized() shouldBe posix("/a")
            windows("""C:\..\a""").normalized() shouldBe windows("""C:\a""")
            windows("""\..\a""").normalized() shouldBe windows("""\a""")
            windows("""\\server\share\..\a""").normalized() shouldBe windows("""\\server\share\a""")
        }

        test("keeps the leading parents of a path relative to a drive") {
            windows("""C:..\a""").normalized() shouldBe windows("""C:..\a""")
        }
    }

    context("resolving") {
        test("appends a relative path and returns an absolute one") {
            posix(ADA).resolve(posix("docs/a")) shouldBe posix("/home/ada/docs/a")
            posix(ADA).resolve("/etc") shouldBe posix("/etc")
            posix(ADA).resolve(posix("")) shouldBe posix(ADA)
            posix("").resolve(posix(DOCS)) shouldBe posix(DOCS)
        }

        test("gives a path rooted at a backslash the drive or the share of the base") {
            windows(WINDOWS_ADA).resolve(windows("""\Temp""")) shouldBe windows("""C:\Temp""")
            windows(ON_DRIVE).resolve(windows("""\Temp""")) shouldBe windows("""C:\Temp""")
            windows("""\\server\share\a""").resolve(windows("""\b""")) shouldBe windows("""\\server\share\b""")
            windows("""\a""").resolve(windows("""\b""")) shouldBe windows("""\b""")
            windows("a").resolve(windows("""\b""")) shouldBe windows("""\b""")
        }

        test("appends a path relative to the same drive and returns one on another drive") {
            windows(WINDOWS_ADA).resolve(windows(ON_DRIVE)) shouldBe windows("""C:\Users\Ada\docs""")
            windows("C:a").resolve(windows("c:b")) shouldBe windows("C:a\\b")
            windows(WINDOWS_ADA).resolve(windows(OTHER_DRIVE)) shouldBe windows(OTHER_DRIVE)
            windows(WINDOWS_ADA).resolve(windows("""D:\a""")) shouldBe windows("""D:\a""")
            windows(SHARE_ROOT).resolve(windows(OTHER_DRIVE)) shouldBe windows(OTHER_DRIVE)
            windows("""D:\a""").resolve(windows(SHARE_ROOT)) shouldBe windows(SHARE)
        }

        test("resolves a sibling") {
            posix("/a/b").resolveSibling(posix("c")) shouldBe posix("/a/c")
            posix("b").resolveSibling(posix("c")) shouldBe posix("c")
        }

        test("refuses another style and a result longer than the limit") {
            shouldThrow<IllegalArgumentException> { posix("/a").resolve(windows("a")) }
            shouldThrow<IllegalArgumentException> { posix("/a").resolveSibling(windows("a")) }
            val long = posix("/" + "a".repeat(FileLimits.MAX_NAME_LENGTH))
            val name = "b".repeat(RESOLVED_NAME_LENGTH)
            val names = posix(List(RESOLVED_NAMES) { name }.joinToString("/"))
            shouldThrow<IllegalArgumentException> { long.resolve(names) }
        }
    }

    context("relativising") {
        test("leads from one path to another") {
            posix("/a/b/c/d").relativeTo(posix("/a/b")) shouldBe posix("c/d")
            posix("/a/x").relativeTo(posix(ABC)) shouldBe posix("../../x")
            posix("/a").relativeTo(posix("/a")) shouldBe posix("")
            posix("a/c/../d").relativeTo(posix("a/./b")) shouldBe posix("../d")
            posix("../b").relativeTo(posix("../a")) shouldBe posix("../b")
        }

        test("resolves back to the target") {
            val base = posix(ABC)
            val target = posix("/a/x/y")

            base.resolve(target.relativeTo(base)).normalized() shouldBe target
        }

        test("refuses other roots, other styles and a climb above an unknown name") {
            shouldThrow<IllegalArgumentException> { posix("a").relativeTo(posix("/a")) }
            shouldThrow<IllegalArgumentException> { windows("a").relativeTo(posix("a")) }
            shouldThrow<IllegalArgumentException> { windows("""D:\a""").relativeTo(windows("""C:\a""")) }
            shouldThrow<IllegalArgumentException> { posix("b").relativeTo(posix("../a")) }
        }

        test("refuses a result longer than the limit") {
            val deep = posix(List(FileLimits.MAX_PATH_LENGTH / HALF - HALF) { "a" }.joinToString("/"))
            val other = posix("b".repeat(FileLimits.MAX_NAME_LENGTH))

            shouldThrow<IllegalArgumentException> { other.relativeTo(deep) }
        }
    }

    context("comparing") {
        test("compares the style first and then the exact text") {
            posix("a") shouldBe posix("a")
            posix("a") shouldNotBe windows("a")
            posix("a") shouldNotBe posix("A")
            posix("a").hashCode() shouldBe posix("a").hashCode()
            posix("a").compareTo(posix("b")) shouldBeLessThan 0
            windows("a").compareTo(posix("b")) shouldBeGreaterThan 0
            (posix("a") as Any).equals(DOCS) shouldBe false
        }
    }

    context("the style of a path") {
        test("is Windows only for Windows") {
            PathStyle.of(HostSystem.Windows) shouldBe PathStyle.Windows
            val others = HostSystem.entries.filter { system -> system != HostSystem.Windows }
            others.map(PathStyle::of).toSet() shouldBe setOf(PathStyle.Posix)
            PathStyle.current shouldBe PathStyle.of(Host.current.system)
            PathStyle.Windows.separator shouldBe '\\'
            PathStyle.Posix.separator shouldBe '/'
        }
    }
})
