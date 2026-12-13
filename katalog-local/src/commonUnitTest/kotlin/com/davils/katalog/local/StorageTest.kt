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
import com.davils.katalog.directories.StorageArea
import com.davils.katalog.directories.StorageDirectories
import com.davils.katalog.directories.directories
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.info
import com.davils.katalog.local.fixture.Platforms
import com.davils.katalog.local.fixture.hostPath
import com.davils.katalog.local.fixture.isPosix
import com.davils.katalog.local.fixture.scratch
import com.davils.knot.environment.Environment
import com.davils.knot.platform.Host
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val NOTE: String = "katalog"
private const val GROUP_AND_OTHERS: Int = 0x3F

private fun storageBelow(portable: HostPath): StorageDirectories = directories {
    application = "katalog-test"
    host = Host.current
    portableRoot = portable
    environment = Environment.EMPTY
}

private suspend fun isOwnerOnly(base: DiskDirectory, area: StorageArea): Boolean {
    val info = base.directory(area.identifier).info()
    val mode = info.permissions?.mode ?: 0
    return mode and GROUP_AND_OTHERS == 0
}

class StorageTest : FunSpec({
    context("the storage directories") {
        test("are mounted under the scheme of their area, created on demand and the runtime one for the owner only") {
            scratch { base ->
                val files = fileSystem(this) {
                    storage(storageBelow(base.hostPath), Platforms.of()) { watcher = WatcherPreference.Disabled }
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

                if (isPosix) isOwnerOnly(base, StorageArea.Runtime) shouldBe true
                if (isPosix) isOwnerOnly(base, StorageArea.Config) shouldBe false
            }
        }

        test("leave out an area the host has no directory for") {
            scratch { base ->
                val config = base.directory("config")
                val storage = directories {
                    application = "katalog-test"
                    host = Host.current
                    environment = Environment.EMPTY
                    home = null
                    temporaryDirectory = null
                    override(StorageArea.Config, config.hostPath)
                }
                val files = fileSystem(this) {
                    storage(storage, Platforms.of()) { watcher = WatcherPreference.Disabled }
                }
                try {
                    files.mounts.map { mount -> mount.scheme } shouldBe listOf(Scheme.of(StorageArea.Config.identifier))
                } finally {
                    withContext(NonCancellable) { files.close() }
                }
            }
        }

        test("share what the block declares") {
            scratch { base ->
                val project = base.directory("project")
                val files = fileSystem(this) {
                    storage(storageBelow(base.hostPath), Platforms.of()) {
                        watcher = WatcherPreference.Disabled
                        isOwnerOnly = true
                    }
                    mount(Scheme.of("project")) {
                        local(Platforms.of()) {
                            root = project.hostPath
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

                if (isPosix) isOwnerOnly(base, StorageArea.Config) shouldBe true
            }
        }
    }
})
