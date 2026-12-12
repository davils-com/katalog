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

import com.davils.katalog.directories.fixture.Hosts
import com.davils.katalog.directories.fixture.environmentOf
import com.davils.katalog.directories.fixture.resolved
import com.davils.katalog.files.PathStyle
import com.davils.knot.environment.Environment
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.maps.shouldBeEmpty as shouldBeEmptyMap

private const val ADA: String = "/home/ada"
private const val ADA_CONFIG: String = "/home/ada/.config/inventory"
private const val ADA_CACHE: String = "/home/ada/.cache/inventory"
private const val CONFIG_HOME: String = "XDG_CONFIG_HOME"
private const val DATA_HOME: String = "XDG_DATA_HOME"
private const val CACHE_HOME: String = "XDG_CACHE_HOME"
private const val ETC_XDG: String = "/etc/xdg/inventory"
private const val CONFIG_DIRS: String = "XDG_CONFIG_DIRS"
private const val DATA_DIRS: String = "XDG_DATA_DIRS"
private const val GRACE: String = "/home/grace"
private const val MAC_ADA: String = "/Users/ada"
private const val APP_DATA: String = "APPDATA"
private const val WINDOWS_ADA: String = """C:\Users\Ada"""
private const val APPLICATION: String = "inventory"

private fun StorageDirectories.text(area: StorageArea): String? = pathOrNull(area)?.toString()

private fun StorageDirectories.system(area: StorageArea): List<String> = systemPaths(area).map(HostPath::toString)

class DirectoriesTest : FunSpec({
    context("on Linux") {
        test("follows the defaults of the XDG Base Directory specification below the home directory") {
            val directories = resolved(Hosts.linux, home = ADA)

            directories.text(StorageArea.Config) shouldBe ADA_CONFIG
            directories.text(StorageArea.Data) shouldBe "/home/ada/.local/share/inventory"
            directories.text(StorageArea.Cache) shouldBe ADA_CACHE
            directories.text(StorageArea.State) shouldBe "/home/ada/.local/state/inventory"
            directories.text(StorageArea.Logs) shouldBe "/home/ada/.local/state/inventory/logs"
            directories.text(StorageArea.Runtime) shouldBe "/home/ada/.local/state/inventory/runtime"
            directories.style shouldBe PathStyle.Posix
            directories.gaps.shouldBeEmptyMap()
            directories.refusedVariables.shouldBeEmpty()
        }

        test("takes the XDG variables of the environment") {
            val variables = mapOf(
                CONFIG_HOME to "/cfg",
                DATA_HOME to "/dat",
                CACHE_HOME to "/cch",
                "XDG_STATE_HOME" to "/sta",
                "XDG_RUNTIME_DIR" to "/run/user/1000",
            )
            val directories = resolved(Hosts.linux, home = ADA, variables = variables)

            directories.text(StorageArea.Config) shouldBe "/cfg/inventory"
            directories.text(StorageArea.Data) shouldBe "/dat/inventory"
            directories.text(StorageArea.Cache) shouldBe "/cch/inventory"
            directories.text(StorageArea.State) shouldBe "/sta/inventory"
            directories.text(StorageArea.Logs) shouldBe "/sta/inventory/logs"
            directories.text(StorageArea.Runtime) shouldBe "/run/user/1000/inventory"
        }

        test("ignores a relative or malformed variable and names it, without its value") {
            val variables = mapOf(CONFIG_HOME to "relative/config", CACHE_HOME to "/a/../b")
            val directories = resolved(Hosts.linux, home = ADA, variables = variables)

            directories.text(StorageArea.Config) shouldBe ADA_CONFIG
            directories.text(StorageArea.Cache) shouldBe ADA_CACHE
            directories.refusedVariables shouldContainExactly listOf(CACHE_HOME, CONFIG_HOME)
            directories.toString() shouldNotContain "relative"
        }

        test("treats an empty variable as unset") {
            val directories = resolved(Hosts.linux, home = ADA, variables = mapOf(CONFIG_HOME to ""))

            directories.text(StorageArea.Config) shouldBe ADA_CONFIG
            directories.refusedVariables.shouldBeEmpty()
        }

        test("refuses a variable whose directory would be longer than the longest path") {
            val long = "/" + List(DirectoriesLimits.MAX_PATH_LENGTH / 201) { "a".repeat(200) }.joinToString("/")
            val directories = resolved(Hosts.linux, home = ADA, variables = mapOf(DATA_HOME to long))

            directories.text(StorageArea.Data) shouldBe "/home/ada/.local/share/inventory"
            directories.refusedVariables shouldContainExactly listOf(DATA_HOME)
        }

        test("lists the shared directories of the system") {
            val directories = resolved(Hosts.linux, home = ADA)

            directories.system(StorageArea.Config) shouldContainExactly listOf(ETC_XDG)
            directories.system(
                StorageArea.Data,
            ) shouldContainExactly listOf("/usr/local/share/inventory", "/usr/share/inventory")
            directories.system(StorageArea.Cache) shouldContainExactly listOf("/var/cache/inventory")
            directories.system(StorageArea.State) shouldContainExactly listOf("/var/lib/inventory")
            directories.system(StorageArea.Logs) shouldContainExactly listOf("/var/log/inventory")
            directories.system(StorageArea.Runtime) shouldContainExactly listOf("/run/inventory")
        }

        test("takes the shared directories of XDG_CONFIG_DIRS and XDG_DATA_DIRS in their order") {
            val variables = mapOf(CONFIG_DIRS to "/opt/b:/opt/a::", DATA_DIRS to "/srv/share")
            val directories = resolved(Hosts.linux, home = ADA, variables = variables)

            directories.system(StorageArea.Config) shouldContainExactly listOf("/opt/b/inventory", "/opt/a/inventory")
            directories.system(StorageArea.Data) shouldContainExactly listOf("/srv/share/inventory")
            directories.refusedVariables.shouldBeEmpty()
        }

        test("leaves out the relative entries of a list and names the variable") {
            val directories = resolved(
                Hosts.linux,
                home = ADA,
                variables = mapOf(CONFIG_DIRS to "/opt/a:rel"),
            )

            directories.system(StorageArea.Config) shouldContainExactly listOf("/opt/a/inventory")
            directories.refusedVariables shouldContainExactly listOf(CONFIG_DIRS)
        }

        test("treats an empty list as unset") {
            val directories = resolved(Hosts.linux, home = ADA, variables = mapOf(CONFIG_DIRS to ""))

            directories.system(StorageArea.Config) shouldContainExactly listOf(ETC_XDG)
        }

        test("falls back to the defaults when no entry of a list is usable") {
            val directories = resolved(Hosts.linux, home = ADA, variables = mapOf(DATA_DIRS to "a:b"))

            directories.system(
                StorageArea.Data,
            ) shouldContainExactly listOf("/usr/local/share/inventory", "/usr/share/inventory")
            directories.refusedVariables shouldContainExactly listOf(DATA_DIRS)
        }

        test("takes at most the longest list of shared directories") {
            val within = List(DirectoriesLimits.MAX_SEARCH_PATHS) { index -> "/opt/$index" }
            val beyond = within + "/opt/extra"

            val kept = resolved(Hosts.linux, ADA, mapOf(CONFIG_DIRS to within.joinToString(":")))
            val cut = resolved(Hosts.linux, ADA, mapOf(CONFIG_DIRS to beyond.joinToString(":")))

            kept.systemPaths(StorageArea.Config).size shouldBe DirectoriesLimits.MAX_SEARCH_PATHS
            kept.refusedVariables.shouldBeEmpty()
            cut.systemPaths(StorageArea.Config).size shouldBe DirectoriesLimits.MAX_SEARCH_PATHS
            cut.refusedVariables shouldContainExactly listOf(CONFIG_DIRS)
        }

        test("searches the directory of the user before the shared ones") {
            val directories = resolved(Hosts.linux, home = ADA)

            directories.searchPaths(StorageArea.Config).map(HostPath::toString) shouldContainExactly
                listOf(ADA_CONFIG, ETC_XDG)
        }

        test("reads the home directory from HOME when the runtime reports none") {
            val directories = resolved(Hosts.linux, home = null, variables = mapOf("HOME" to GRACE))

            directories.text(StorageArea.Config) shouldBe "/home/grace/.config/inventory"
        }

        test("ignores a reported home directory that is no absolute path") {
            val directories = resolved(Hosts.linux, home = "relative", variables = mapOf("HOME" to GRACE))

            directories.text(StorageArea.Config) shouldBe "/home/grace/.config/inventory"
        }

        test("has no directory of the user without a home directory, unless a variable names it") {
            val directories = resolved(Hosts.linux, home = null, variables = mapOf("XDG_RUNTIME_DIR" to "/run/user/1"))

            directories.location(
                StorageArea.Config,
            ) shouldBe StorageLocation.Missing(StorageArea.Config, StorageGap.HomeUnknown)
            directories.gaps[StorageArea.Data] shouldBe StorageGap.HomeUnknown
            directories.text(StorageArea.Runtime) shouldBe "/run/user/1/inventory"
            val searched = directories.searchPaths(StorageArea.Config)
            searched.map(HostPath::toString) shouldContainExactly listOf(ETC_XDG)
        }

        test("fails to give a path that is missing, naming why") {
            val directories = resolved(Hosts.linux, home = null)

            val failure = shouldThrow<IllegalStateException> { directories.path(StorageArea.Cache) }

            failure.message shouldContain "HomeUnknown"
        }
    }

    context("on FreeBSD") {
        test("follows the XDG conventions as well") {
            resolved(Hosts.freeBsd, home = ADA).text(StorageArea.Config) shouldBe ADA_CONFIG
        }
    }

    context("under Node.js") {
        test("follows the conventions of the system behind it") {
            resolved(Hosts.node, home = null, mapOf("HOME" to ADA)).text(StorageArea.Cache) shouldBe
                ADA_CACHE
        }
    }

    context("on macOS") {
        test("keeps every area below the Library of the user") {
            val directories = resolved(
                Hosts.macOs,
                home = MAC_ADA,
                variables = mapOf("TMPDIR" to "/var/folders/x/T"),
            )

            directories.text(StorageArea.Config) shouldBe "/Users/ada/Library/Application Support/inventory/config"
            directories.text(StorageArea.Data) shouldBe "/Users/ada/Library/Application Support/inventory/data"
            directories.text(StorageArea.State) shouldBe "/Users/ada/Library/Application Support/inventory/state"
            directories.text(StorageArea.Cache) shouldBe "/Users/ada/Library/Caches/inventory"
            directories.text(StorageArea.Logs) shouldBe "/Users/ada/Library/Logs/inventory"
            directories.text(StorageArea.Runtime) shouldBe "/var/folders/x/T/inventory"
        }

        test("takes the temporary directory of the runtime when TMPDIR is not set") {
            resolved(Hosts.macOs, MAC_ADA, temporary = "/private/tmp/x").text(StorageArea.Runtime) shouldBe
                "/private/tmp/x/inventory"
        }

        test("falls back to the caches of the user without a temporary directory") {
            resolved(Hosts.macOs, MAC_ADA).text(StorageArea.Runtime) shouldBe
                "/Users/ada/Library/Caches/inventory/runtime"
        }

        test("lists the shared directories of the machine") {
            val directories = resolved(Hosts.macOs, home = MAC_ADA)

            directories.system(
                StorageArea.Config,
            ) shouldContainExactly listOf("/Library/Application Support/inventory/config")
            directories.system(
                StorageArea.Data,
            ) shouldContainExactly listOf("/Library/Application Support/inventory/data")
            directories.system(
                StorageArea.State,
            ) shouldContainExactly listOf("/Library/Application Support/inventory/state")
            directories.system(StorageArea.Cache) shouldContainExactly listOf("/Library/Caches/inventory")
            directories.system(StorageArea.Logs) shouldContainExactly listOf("/Library/Logs/inventory")
            directories.system(StorageArea.Runtime) shouldContainExactly listOf("/var/run/inventory")
        }
    }

    context("on Windows") {
        test("keeps roaming and local areas apart") {
            val variables = mapOf(
                APP_DATA to """C:\Users\Ada\AppData\Roaming""",
                "LOCALAPPDATA" to """C:\Users\Ada\AppData\Local""",
                "TEMP" to """C:\Users\Ada\AppData\Local\Temp""",
            )
            val directories = resolved(Hosts.windows, home = WINDOWS_ADA, variables = variables)

            directories.text(StorageArea.Config) shouldBe """C:\Users\Ada\AppData\Roaming\inventory\config"""
            directories.text(StorageArea.Data) shouldBe """C:\Users\Ada\AppData\Roaming\inventory\data"""
            directories.text(StorageArea.Cache) shouldBe """C:\Users\Ada\AppData\Local\inventory\cache"""
            directories.text(StorageArea.State) shouldBe """C:\Users\Ada\AppData\Local\inventory\state"""
            directories.text(StorageArea.Logs) shouldBe """C:\Users\Ada\AppData\Local\inventory\logs"""
            directories.text(StorageArea.Runtime) shouldBe """C:\Users\Ada\AppData\Local\Temp\inventory"""
            directories.style shouldBe PathStyle.Windows
        }

        test("derives every area from the profile when no variable is set") {
            val directories = resolved(
                Hosts.windows,
                home = null,
                variables = mapOf("USERPROFILE" to """D:\Profiles\Ada"""),
            )

            directories.text(StorageArea.Config) shouldBe """D:\Profiles\Ada\AppData\Roaming\inventory\config"""
            directories.text(StorageArea.Cache) shouldBe """D:\Profiles\Ada\AppData\Local\inventory\cache"""
            directories.text(StorageArea.Runtime) shouldBe """D:\Profiles\Ada\AppData\Local\Temp\inventory"""
        }

        test("finds the runtime directory in TMP, the runtime and LOCALAPPDATA in that order") {
            val tmp = resolved(Hosts.windows, WINDOWS_ADA, mapOf("TMP" to """E:\tmp"""))
            val reported = resolved(Hosts.windows, WINDOWS_ADA, temporary = """F:\temp""")
            val local = resolved(Hosts.windows, null, mapOf("LOCALAPPDATA" to """G:\Local"""))

            tmp.text(StorageArea.Runtime) shouldBe """E:\tmp\inventory"""
            reported.text(StorageArea.Runtime) shouldBe """F:\temp\inventory"""
            local.text(StorageArea.Runtime) shouldBe """G:\Local\Temp\inventory"""
        }

        test("refuses a POSIX path in a variable") {
            val directories = resolved(
                Hosts.windows,
                home = WINDOWS_ADA,
                variables = mapOf(APP_DATA to ADA),
            )

            directories.text(StorageArea.Config) shouldBe """C:\Users\Ada\AppData\Roaming\inventory\config"""
            directories.refusedVariables shouldContainExactly listOf(APP_DATA)
        }

        test("shares the areas below PROGRAMDATA and no runtime directory") {
            val default = resolved(Hosts.windows, home = WINDOWS_ADA)
            val moved = resolved(
                Hosts.windows,
                home = WINDOWS_ADA,
                variables = mapOf("PROGRAMDATA" to """D:\Shared"""),
            )

            default.system(StorageArea.Config) shouldContainExactly listOf("""C:\ProgramData\inventory\config""")
            default.system(StorageArea.Logs) shouldContainExactly listOf("""C:\ProgramData\inventory\logs""")
            default.systemPaths(StorageArea.Runtime).shouldBeEmpty()
            moved.system(StorageArea.State) shouldContainExactly listOf("""D:\Shared\inventory\state""")
        }
    }

    context("where no convention applies") {
        test("an unknown system has no directory") {
            val directories = resolved(Hosts.unknown, home = ADA)

            directories.gaps shouldBe StorageArea.entries.associateWith { StorageGap.SystemUnknown }
            directories.systemPaths(StorageArea.Config).shouldBeEmpty()
        }

        test("an unknown WebAssembly host has no directory") {
            val directories = resolved(Hosts.unknownWasm, home = ADA)

            directories.gaps shouldBe StorageArea.entries.associateWith { StorageGap.RuntimeUnsupported }
        }

        test("a browser has no directory") {
            val directories = resolved(Hosts.browser, home = ADA)

            directories.gaps shouldBe StorageArea.entries.associateWith { StorageGap.RuntimeUnsupported }
            directories.searchPaths(StorageArea.Data).shouldBeEmpty()
        }
    }

    context("a portable root") {
        test("holds every area of the user and no shared directory") {
            val root = HostPath.parse("/opt/inventory", PathStyle.Posix)
            val directories = directories {
                application = APPLICATION
                host = Hosts.linux
                home = ADA
                portableRoot = root
                environment = Environment.EMPTY
            }

            StorageArea.entries.forEach { area -> directories.path(area) shouldBe root.resolve(area.identifier) }
            directories.systemPaths(StorageArea.Config).shouldBeEmpty()
        }

        test("works where no convention applies") {
            val directories = directories {
                application = APPLICATION
                host = Hosts.browser
                portableRoot = HostPath.parse("/data", PathStyle.Posix)
            }

            directories.gaps.shouldBeEmptyMap()
        }
    }

    context("an override") {
        test("wins over the portable root and the system") {
            val cache = HostPath.parse("/fast/cache", PathStyle.Posix)
            val directories = directories {
                application = APPLICATION
                host = Hosts.linux
                home = ADA
                environment = Environment.EMPTY
                portableRoot = HostPath.parse("/opt/inventory", PathStyle.Posix)
                override(StorageArea.Cache, cache)
            }

            directories.path(StorageArea.Cache) shouldBe cache
            directories.text(StorageArea.Config) shouldBe "/opt/inventory/config"
        }
    }

    context("the name of the application") {
        test("carries the qualifier into the leaf") {
            val directories = directories {
                application = APPLICATION
                qualifier = "preview"
                host = Hosts.linux
                home = ADA
                environment = Environment.EMPTY
            }

            directories.leaf shouldBe "inventory-preview"
            directories.qualifier shouldBe "preview"
            directories.application shouldBe APPLICATION
            directories.text(StorageArea.Config) shouldBe "/home/ada/.config/inventory-preview"
        }

        test("refuses names that are no kebab names, too long or reserved by Windows") {
            listOf("", "Inventory", "in ventory", "con", "a".repeat(DirectoriesLimits.MAX_APPLICATION_LENGTH + 1))
                .forEach { name ->
                    val failure = shouldThrow<ValidationException> {
                        directories {
                            application = name
                            host = Hosts.linux
                        }
                    }
                    failure.report.violations.map { violation -> violation.code } shouldContainExactly
                        listOf(DirectoriesViolationCodes.INVALID_APPLICATION)
                }
        }

        test("accepts the longest name") {
            directories {
                application = "a".repeat(DirectoriesLimits.MAX_APPLICATION_LENGTH)
                host = Hosts.linux
            }.application.length shouldBe DirectoriesLimits.MAX_APPLICATION_LENGTH
        }

        test("refuses a qualifier that is no kebab name") {
            val failure = shouldThrow<ValidationException> {
                directories {
                    application = APPLICATION
                    qualifier = "Pre View"
                    host = Hosts.linux
                }
            }

            failure.report.violations
                .single()
                .code shouldBe DirectoriesViolationCodes.INVALID_QUALIFIER
        }
    }

    context("the declaration") {
        test("refuses paths of another style and duplicate overrides, all at once") {
            val failure = shouldThrow<ValidationException> {
                directories {
                    application = APPLICATION
                    host = Hosts.windows
                    portableRoot = HostPath.parse("/opt", PathStyle.Posix)
                    override(StorageArea.Cache, HostPath.parse("/cache", PathStyle.Posix))
                    override(StorageArea.Data, HostPath.parse("""D:\data""", PathStyle.Windows))
                    override(StorageArea.Data, HostPath.parse("""E:\data""", PathStyle.Windows))
                }
            }

            failure.report.violations.map { violation -> violation.code } shouldContainExactly listOf(
                DirectoriesViolationCodes.STYLE_MISMATCH,
                DirectoriesViolationCodes.STYLE_MISMATCH,
                DirectoriesViolationCodes.DUPLICATE_OVERRIDE,
            )
            failure.message shouldNotContain "/cache"
        }

        test("compares and shows itself without a path") {
            val first = configurationOf()
            val second = configurationOf()

            first shouldBe second
            first.hashCode() shouldBe second.hashCode()
            first shouldNotBe configurationOf(application = "other")
            first.equals(APPLICATION) shouldBe false
            first.style shouldBe PathStyle.Posix
            first.toString() shouldBe
                "DirectoriesConfiguration(application=inventory, qualifier=none, system=linux, overrides=[cache])"
            first.toString() shouldNotContain "/fast"
        }
    }

    context("the resolved directories") {
        test("compare by every directory and show no path") {
            val first = resolved(Hosts.linux, home = ADA)
            val second = resolved(Hosts.linux, home = ADA)
            val other = resolved(Hosts.linux, home = GRACE)

            first shouldBe second
            first.hashCode() shouldBe second.hashCode()
            first shouldNotBe other
            first.equals(APPLICATION) shouldBe false
            first.toString() shouldNotContain "/home"
            first.toString() shouldContain "leaf=inventory"
        }

        test("show their locations without a path") {
            val resolvedLocation = resolved(Hosts.linux, ADA).location(StorageArea.Config)
            val missing = StorageLocation.Missing(StorageArea.Config, StorageGap.HomeUnknown)

            resolvedLocation.toString() shouldBe "Resolved(area=config, path=<Posix path>)"
            missing.toString() shouldBe "Missing(area=config, gap=HomeUnknown)"
            missing.pathOrNull shouldBe null
            resolvedLocation shouldNotBe missing
            missing shouldNotBe resolvedLocation
            missing.hashCode() shouldBe StorageLocation.Missing(StorageArea.Config, StorageGap.HomeUnknown).hashCode()
            val again = resolved(Hosts.linux, ADA).location(StorageArea.Config)
            resolvedLocation.hashCode() shouldBe again.hashCode()
        }

        test("name each area by its identifier") {
            StorageArea.entries.map(StorageArea::toString) shouldContainExactly
                listOf("config", "data", "cache", "state", "logs", "runtime")
        }

        test("use the facts of the running program by default") {
            val directories = directories { application = APPLICATION }

            directories.style shouldBe PathStyle.current
            environmentOf(emptyMap()).names.shouldBeEmptyCollection()
        }
    }
})

private fun configurationOf(application: String = APPLICATION): DirectoriesConfiguration {
    val builder = DirectoriesBuilder()
    builder.application = application
    builder.host = Hosts.linux
    builder.environment = Environment.EMPTY
    builder.override(StorageArea.Cache, HostPath.parse("/fast/cache", PathStyle.Posix))
    return builder.build()
}

private fun Set<String>.shouldBeEmptyCollection() {
    isEmpty() shouldBe true
}
