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

package com.davils.katalog.local.internal

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.WatcherPreference
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.fixture.MemoryDisk
import com.davils.katalog.local.internal.host.fixture.failure
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.local.internal.host.fixture.value
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import com.davils.katalog.local.internal.watch.DirectoryChangesWatcher
import com.davils.katalog.local.internal.watch.FsEventsWatcher
import com.davils.katalog.local.internal.watch.JdkWatcher
import com.davils.katalog.local.internal.watch.fixture.FakeNativeWatchApis
import com.davils.katalog.local.internal.watch.fixture.FakeWatchServiceApi
import com.davils.knot.platform.HostSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val REAL_ROOT: String = "/real/katalog"

class SelectionTest : FunSpec({
    context("the disks of a style") {
        test("are the JDK and the native fallback on POSIX and the native disk on Windows") {
            val jdk = MemoryDisk()
            val native = MemoryDisk()
            val windows = MemoryDisk(style = PathStyle.Windows)

            DiskSelection(
                posix = { jdk },
                nativePosix = { native },
                windows = { windows },
            ).candidates(PathStyle.Posix) shouldBe
                listOf(jdk, native)
            DiskSelection(
                posix = { jdk },
                nativePosix = { null },
                windows = { null },
            ).candidates(PathStyle.Posix) shouldBe listOf(jdk)
            DiskSelection(
                posix = { jdk },
                nativePosix = { null },
                windows = { windows },
            ).candidates(PathStyle.Windows) shouldBe
                listOf(windows)
            DiskSelection(
                posix = { jdk },
                nativePosix = { null },
                windows = { null },
            ).candidates(PathStyle.Windows) shouldBe emptyList()
        }
    }

    context("the kind of watcher") {
        test("follows the preference and the system and falls back to the JDK without the native library") {
            WatcherSelection.kindOf(
                WatcherPreference.Disabled,
                HostSystem.MacOs,
                isNativeLoaded = true,
            ) shouldBe WatcherKind.None
            WatcherSelection.kindOf(
                WatcherPreference.Jdk,
                HostSystem.MacOs,
                isNativeLoaded = true,
            ) shouldBe WatcherKind.Jdk
            WatcherSelection.kindOf(
                WatcherPreference.Native,
                HostSystem.MacOs,
                isNativeLoaded = true,
            ) shouldBe WatcherKind.FsEvents
            WatcherSelection.kindOf(WatcherPreference.Native, HostSystem.Windows, isNativeLoaded = true) shouldBe
                WatcherKind.DirectoryChanges
            WatcherSelection.kindOf(
                WatcherPreference.Native,
                HostSystem.Windows,
                isNativeLoaded = false,
            ) shouldBe WatcherKind.Jdk
            WatcherSelection.kindOf(
                WatcherPreference.Native,
                HostSystem.Linux,
                isNativeLoaded = true,
            ) shouldBe WatcherKind.Jdk
        }
    }

    context("the watcher factory") {
        test("opens the watcher of each kind") {
            val native = FakeNativeWatchApis()
            val factory = WatcherFactory(
                jdk = { HostResult.Ok(FakeWatchServiceApi()) },
                fsEvents = native,
                directoryChanges = native,
            )
            val posix = WatchRoot(path = posixRoot, realPath = REAL_ROOT) { true }
            val windows = WatchRoot(path = windowsRoot, realPath = "") { true }

            factory.open(WatcherKind.None, posix).value() shouldBe null
            val jdk = factory.open(WatcherKind.Jdk, posix).value()
            val fsEvents = factory.open(WatcherKind.FsEvents, posix).value()
            val changes = factory.open(WatcherKind.DirectoryChanges, windows).value()

            jdk.shouldBeInstanceOf<JdkWatcher>()
            fsEvents.shouldBeInstanceOf<FsEventsWatcher>()
            changes.shouldBeInstanceOf<DirectoryChangesWatcher>()
            native.opened shouldBe listOf(REAL_ROOT, """\\?\C:\srv\katalog""")
        }

        test("is unsupported without the native interfaces and reports a failing service") {
            val factory = WatcherFactory(
                jdk = { HostFailure.Unsupported.failed() },
                fsEvents = null,
                directoryChanges = null,
            )
            val posix = WatchRoot(path = posixRoot, realPath = REAL_ROOT) { true }

            factory.open(WatcherKind.Jdk, posix).failure() shouldBe HostFailure.Unsupported
            factory.open(WatcherKind.FsEvents, posix).failure() shouldBe HostFailure.Unsupported
            factory.open(WatcherKind.DirectoryChanges, posix).failure() shouldBe HostFailure.Unsupported
        }
    }
})
