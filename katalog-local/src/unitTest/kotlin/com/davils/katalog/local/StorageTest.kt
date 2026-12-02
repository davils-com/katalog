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
import com.davils.katalog.core.writeText
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.katalog.directories.StorageArea
import com.davils.katalog.directories.directories
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.internal.host.HostPermission
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.knot.environment.Environment
import com.davils.knot.platform.Host
import com.davils.knot.platform.hostProbe
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private val linux: Host = Host.detect(
    hostProbe {
        isJvm = true
        osName = "Linux"
        osArch = "amd64"
        javaVersion = "25.0.1"
    },
)

private val portable: HostPath = HostPath.parse("/opt/katalog", PathStyle.Posix)

private const val NOTE: String = "katalog"

class StorageTest : FunSpec({
    context("the storage directories") {
        test("are mounted under the scheme of their area, created on demand and the runtime one for the owner only") {
            val disk = MemoryDisk()
            val platform = Platforms.of(disk)
            val storage = directories {
                application = "katalog-test"
                host = linux
                portableRoot = portable
                environment = Environment.EMPTY
            }
            val files = fileSystem(this) {
                storage(storage, platform) {
                    style = PathStyle.Posix
                    watcher = WatcherPreference.Disabled
                }
            }
            try {
                StorageArea.entries.forEach { area ->
                    val written = files.writeText(Path.parse("${area.identifier}://notes.txt"), NOTE)
                    written.shouldBeInstanceOf<FileResult.Success<*>>()
                }
                val schemes = files.mounts.map { mount -> mount.scheme }
                schemes.toSet() shouldBe StorageArea.entries.map { area -> Scheme.of(area.identifier) }.toSet()
            } finally {
                withContext(NonCancellable) { files.close() }
            }

            val runtime = disk.root(portable.resolve(StorageArea.Runtime.identifier)).permissions
            val config = disk.root(portable.resolve(StorageArea.Config.identifier)).permissions
            runtime shouldBe HostPermission.directory(isOwnerOnly = true)
            config shouldBe HostPermission.directory(isOwnerOnly = false)
        }

        test("share what the block declares") {
            val disk = MemoryDisk()
            val storage = directories {
                application = "katalog-test"
                host = linux
                portableRoot = portable
                environment = Environment.EMPTY
            }
            val files = fileSystem(this) {
                storage(storage, Platforms.of(disk)) {
                    style = PathStyle.Posix
                    watcher = WatcherPreference.Disabled
                    isOwnerOnly = true
                }
                mount(Scheme.of("project")) {
                    local(Platforms.of(disk)) {
                        style = PathStyle.Posix
                        root = posixRoot
                        isRootCreated = true
                        watcher = WatcherPreference.Disabled
                    }
                }
            }
            try {
                files.writeText(Path.parse("config://notes.txt"), NOTE).shouldBeInstanceOf<FileResult.Success<*>>()
                files.writeText(Path.parse("project://notes.txt"), NOTE).shouldBeInstanceOf<FileResult.Success<*>>()
            } finally {
                withContext(NonCancellable) { files.close() }
            }

            disk.root(portable.resolve(StorageArea.Config.identifier)).permissions shouldBe
                HostPermission.directory(isOwnerOnly = true)
        }
    }
})
