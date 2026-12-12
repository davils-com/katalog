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

package com.davils.katalog.directories

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val TWO_BYTE_NAME: Int = 128
private const val SEGMENT: Int = 199
private const val DIGITS: Int = 10
private const val ADA_CONFIG: String = "/home/ada/.config"
private const val CONFIG: String = ".config"
private const val ADA: String = "/home/ada"
private const val DATA: String = "/data"
private const val HOME: String = "/home"

private fun posix(text: String): HostPath = HostPath.parse(text, PathStyle.Posix)

private fun windows(text: String): HostPath = HostPath.parse(text, PathStyle.Windows)

private fun posixProblem(text: String): HostPathProblem? = HostPath.problemOf(text, PathStyle.Posix)

private fun windowsProblem(text: String): HostPathProblem? = HostPath.problemOf(text, PathStyle.Windows)

class HostPathTest : FunSpec({
    context("a POSIX path") {
        test("keeps its names and writes them with slashes") {
            val path = posix(ADA_CONFIG)

            path.names shouldBe listOf("home", "ada", CONFIG)
            path.rootText shouldBe "/"
            path.toString() shouldBe ADA_CONFIG
            path.name shouldBe CONFIG
        }

        test("collapses repeated separators and drops the current directory") {
            posix("//home//./ada/").toString() shouldBe ADA
        }

        test("is the same location as its file path") {
            val path = posix(ADA_CONFIG)

            path.toFilePath() shouldBe FilePath.parse(ADA_CONFIG, PathStyle.Posix)
            path.toFilePath().isAbsolute shouldBe true
            windows("""\\files\home\ada""").rootText shouldBe """\\files\home\"""
            posix(ADA).resolve() shouldBe posix(ADA)
        }

        test("is a root without names") {
            val root = posix("/")

            root.names.shouldBeEmpty()
            root.name shouldBe null
            root.parent shouldBe null
            root.toString() shouldBe "/"
        }

        test("keeps a pair of surrogates") {
            posix("/home/\uD83D\uDE00").name shouldBe "\uD83D\uDE00"
        }

        test("allows Windows characters in a name") {
            posix("/data/a:b<c>").name shouldBe "a:b<c>"
        }

        test("refuses a text that is empty, relative or too long") {
            posixProblem("") shouldBe HostPathProblem.Empty
            posixProblem("home/ada") shouldBe HostPathProblem.NotAbsolute
            posixProblem("/" + "a".repeat(DirectoriesLimits.MAX_PATH_LENGTH)) shouldBe HostPathProblem.TooLong
        }

        test("refuses a parent name, a control character and an unpaired surrogate") {
            posixProblem("/home/../etc") shouldBe HostPathProblem.ParentName
            posixProblem("/home/a\u0000b") shouldBe HostPathProblem.InvalidCharacter
            posixProblem("/home/a\u001bb") shouldBe HostPathProblem.InvalidCharacter
            posixProblem("/home/a\uD800") shouldBe HostPathProblem.InvalidCharacter
            posixProblem("/home/\uDC00a") shouldBe HostPathProblem.InvalidCharacter
            posixProblem("/home/\uD800a") shouldBe HostPathProblem.InvalidCharacter
        }

        test("counts the length of a name in UTF-8 bytes") {
            posixProblem("/" + "a".repeat(DirectoriesLimits.MAX_NAME_LENGTH)) shouldBe null
            posixProblem("/" + "a".repeat(DirectoriesLimits.MAX_NAME_LENGTH + 1)) shouldBe HostPathProblem.NameTooLong
            posixProblem("/" + "\u00e9".repeat(TWO_BYTE_NAME)) shouldBe HostPathProblem.NameTooLong
        }

        test("accepts a text of exactly the longest length") {
            val name = "a".repeat(254)
            val names = DirectoriesLimits.MAX_PATH_LENGTH / (name.length + 1)
            val prefix = "/$name".repeat(names)
            val rest = DirectoriesLimits.MAX_PATH_LENGTH - prefix.length - 1
            val text = prefix + "/" + "b".repeat(rest)

            text.length shouldBe DirectoriesLimits.MAX_PATH_LENGTH
            posixProblem(text) shouldBe null
        }
    }

    context("a Windows path") {
        test("keeps a drive and writes its names with backslashes") {
            val path = windows("c:/Users/Ada")

            path.rootText shouldBe """C:\"""
            path.names shouldBe listOf("Users", "Ada")
            path.toString() shouldBe """C:\Users\Ada"""
        }

        test("keeps a share") {
            val path = windows("""\\server\share\folder""")

            path.rootText shouldBe """\\server\share\"""
            path.toString() shouldBe """\\server\share\folder"""
        }

        test("reads the extended forms of a drive and a share") {
            windows("""\\?\C:\Data""").toString() shouldBe """C:\Data"""
            windows("""\\?\UNC\server\share\a""").toString() shouldBe """\\server\share\a"""
            windows("""\\?\unc\server\share""").toString() shouldBe """\\server\share\"""
        }

        test("refuses an extended form that names no drive or share") {
            windowsProblem("""\\?\""") shouldBe HostPathProblem.DeviceNamespace
            windowsProblem("""\\?\UNC\server""") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("\u00e9:\\Data") shouldBe HostPathProblem.InvalidCharacter
        }

        test("refuses the namespaces of devices") {
            windowsProblem("""\\.\pipe\name""") shouldBe HostPathProblem.DeviceNamespace
            windowsProblem("""\??\C:\Data""") shouldBe HostPathProblem.DeviceNamespace
            windowsProblem("""\\?\Volume{0}\Data""") shouldBe HostPathProblem.DeviceNamespace
        }

        test("refuses a path relative to a drive or to the current drive") {
            windowsProblem("C:Data") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("""\Data""") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("""1:\Data""") shouldBe HostPathProblem.InvalidCharacter
            windowsProblem("\u0131:\\Data") shouldBe HostPathProblem.InvalidCharacter
            windowsProblem("C:") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("Data") shouldBe HostPathProblem.NotAbsolute
        }

        test("refuses a share without a server or a name") {
            windowsProblem("""\\server""") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("""\\server\""") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("""\\\share""") shouldBe HostPathProblem.NotAbsolute
            windowsProblem("""\\ser:ver\share""") shouldBe HostPathProblem.InvalidCharacter
            windowsProblem("""\\server\CON""") shouldBe HostPathProblem.ReservedName
        }

        test("refuses the characters, endings and names Windows reserves") {
            windowsProblem("""C:\a<b""") shouldBe HostPathProblem.InvalidCharacter
            windowsProblem("""C:\a|b""") shouldBe HostPathProblem.InvalidCharacter
            windowsProblem("C:\\a\u0007") shouldBe HostPathProblem.InvalidCharacter
            windowsProblem("""C:\name.""") shouldBe HostPathProblem.TrailingDotOrSpace
            windowsProblem("""C:\name """) shouldBe HostPathProblem.TrailingDotOrSpace
            windowsProblem("""C:\..""") shouldBe HostPathProblem.ParentName
        }

        test("refuses the names of devices in any letter case and with an extension") {
            val devices = listOf("CON", "prn", "Aux", "nul.txt", "COM1", "lpt9", "COM\u00b9", "LPT\u00b2")
            val consoles = listOf("CONIN$", "conout$", "CLOCK$", "con .txt")
            (devices + consoles)
                .forEach { name -> windowsProblem("C:\\$name") shouldBe HostPathProblem.ReservedName }
        }

        test("allows names that only resemble a device") {
            listOf("COM10", "CONSOLE", "LPT", "COMA", "nulls", "AUX1").forEach { name ->
                windowsProblem("C:\\$name") shouldBe null
            }
        }

        test("counts the length of a name in UTF-16 code units") {
            windowsProblem("""C:\""" + "a".repeat(DirectoriesLimits.MAX_NAME_LENGTH)) shouldBe null
            windowsProblem("""C:\""" + "\u00e9".repeat(DirectoriesLimits.MAX_NAME_LENGTH)) shouldBe null
            windowsProblem(
                """C:\""" + "a".repeat(DirectoriesLimits.MAX_NAME_LENGTH + 1),
            ) shouldBe HostPathProblem.NameTooLong
        }
    }

    context("the extended text") {
        test("prefixes a drive and a share for the long-path APIs of Windows") {
            windows("""C:\Data""").toExtendedText() shouldBe """\\?\C:\Data"""
            windows("""\\server\share\a""").toExtendedText() shouldBe """\\?\UNC\server\share\a"""
        }

        test("leaves a POSIX path as it is") {
            posix(DATA).toExtendedText() shouldBe DATA
        }
    }

    context("resolve") {
        test("appends names below the path") {
            val below = posix(HOME).resolve("ada", CONFIG)
            val drive = windows("""C:\""").resolve("Users")

            below.toString() shouldBe ADA_CONFIG
            drive.toString() shouldBe """C:\Users"""
        }

        test("refuses a child that is no single name") {
            shouldThrow<IllegalArgumentException> { posix(HOME).resolve("a/b") }
            shouldThrow<IllegalArgumentException> { posix(HOME).resolve("..") }
            shouldThrow<IllegalArgumentException> { windows("""C:\""").resolve("CON") }
            shouldThrow<IllegalArgumentException> { windows("""C:\""").resolve("""a\b""") }
        }

        test("refuses a result beyond the longest path") {
            val start = posix("/" + "a".repeat(SEGMENT + 1))
            val long = start.resolveMany(DirectoriesLimits.MAX_PATH_LENGTH / (SEGMENT + 2) - 1)

            shouldThrow<IllegalArgumentException> { long.resolve("b".repeat(DirectoriesLimits.MAX_NAME_LENGTH)) }
        }
    }

    context("resolving without failing") {
        test("gives null for a child that is no single name") {
            posix(HOME).resolveOrNull(listOf("a/b")) shouldBe null
        }

        test("gives null for a result beyond the longest path") {
            val start = posix("/" + "a".repeat(SEGMENT + 1))
            val long = start.resolveMany(DirectoriesLimits.MAX_PATH_LENGTH / (SEGMENT + 2) - 1)

            long.resolveOrNull(listOf("b".repeat(DirectoriesLimits.MAX_NAME_LENGTH))) shouldBe null
            long.resolveOrNull(listOf("b")) shouldNotBe null
        }
    }

    context("the relation of two paths") {
        test("tells whether a path lies below another") {
            val base = posix(ADA)

            posix(ADA_CONFIG).startsWith(base) shouldBe true
            base.startsWith(base) shouldBe true
            posix("/home/adam").startsWith(base) shouldBe false
            posix(HOME).startsWith(base) shouldBe false
            windows("""C:\home\ada""").startsWith(windows("""D:\home""")) shouldBe false
        }

        test("compares letter case exactly, also on Windows") {
            windows("""C:\Users\Ada""").startsWith(windows("C:\\users")) shouldBe false
        }

        test("never relates paths of two styles") {
            posix("/C:/a").startsWith(windows("""C:\""")) shouldBe false
        }

        test("returns the names below a base") {
            posix(ADA_CONFIG).relativeTo(posix(HOME)) shouldBe listOf("ada", CONFIG)
            posix(HOME).relativeTo(posix(ADA)) shouldBe null
        }

        test("goes up one level at a time") {
            posix(ADA).parent shouldBe posix(HOME)
            posix(HOME).parent shouldBe posix("/")
        }
    }

    context("equality and order") {
        test("holds between paths of the same text and style") {
            posix("/home//ada") shouldBe posix(ADA)
            posix(ADA).hashCode() shouldBe posix(ADA).hashCode()
            posix(HOME) shouldNotBe windows("""C:\home""")
            posix(HOME).equals(HOME) shouldBe false
        }

        test("orders paths by their text") {
            listOf(
                posix("/b"),
                posix("/a/c"),
                posix("/a"),
            ).sorted() shouldBe listOf(posix("/a"), posix("/a/c"), posix("/b"))
        }
    }

    context("parsing") {
        test("names the problem and escapes the text when it fails") {
            val failure = shouldThrow<IllegalArgumentException> { HostPath.parse("rel\u001bative", PathStyle.Posix) }

            failure.message shouldContain "NotAbsolute"
            failure.message shouldContain "\\u{001B}"
        }

        test("returns null instead of failing") {
            HostPath.parseOrNull("relative", PathStyle.Posix) shouldBe null
            HostPath.parseOrNull(HOME, PathStyle.Posix) shouldBe posix(HOME)
            HostPath.problemOf(HOME, PathStyle.Posix) shouldBe null
        }

        test("uses the style of the running program by default") {
            val style = PathStyle.current
            val text = DATA.takeIf { style == PathStyle.Posix } ?: """C:\data"""

            HostPath.parse(text).style shouldBe style
            HostPath.parseOrNull(text) shouldNotBe null
            HostPath.problemOf(text) shouldBe null
            HostPath.problemOfName("data") shouldBe null
        }

        test("checks single names") {
            HostPath.problemOfName("", PathStyle.Posix) shouldBe HostPathProblem.InvalidCharacter
            HostPath.problemOfName(".", PathStyle.Windows) shouldBe HostPathProblem.InvalidCharacter
            HostPath.problemOfName("a/b", PathStyle.Posix) shouldBe HostPathProblem.InvalidCharacter
            HostPath.problemOfName("""a\b""", PathStyle.Windows) shouldBe HostPathProblem.InvalidCharacter
            HostPath.problemOfName("""a\b""", PathStyle.Posix) shouldBe null
        }
    }

    context("the style of a system") {
        test("is Windows for Windows and POSIX for every other system") {
            HostSystem.entries.forEach { system ->
                val expected = PathStyle.Windows.takeIf { system == HostSystem.Windows } ?: PathStyle.Posix
                PathStyle.of(system) shouldBe expected
            }
        }

        test("follows the host of the running program") {
            PathStyle.current shouldBe PathStyle.of(Host.current.system)
        }

        test("writes its separator") {
            PathStyle.Posix.separator shouldBe '/'
            PathStyle.Windows.separator shouldBe '\\'
        }
    }
})

private fun HostPath.resolveMany(count: Int): HostPath =
    (1..count).fold(this) { path, index -> path.resolve("a".repeat(SEGMENT) + index % DIGITS) }
