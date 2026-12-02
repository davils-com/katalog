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

import com.davils.katalog.directories.toHostPath
import com.davils.katalog.local.internal.binding.NativeApis
import com.davils.katalog.local.internal.fixture.Disks
import com.davils.katalog.local.internal.fixture.Disks.value
import com.davils.katalog.local.internal.fixture.locked
import com.davils.katalog.local.internal.host.HostOptions
import com.davils.katalog.local.internal.host.LockMode
import com.davils.katalog.local.internal.host.NodeKind
import com.davils.katalog.local.internal.watch.WatchHint
import com.davils.katalog.local.internal.watch.Watcher
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val NOTES: String = "notes"
private const val HELLO: String = "hello"
private const val INNER: String = "inner"
private const val ROUNDS: Int = 100

private fun Watcher.awaitHint(name: String): List<WatchHint> {
    val hints = ArrayList<WatchHint>()
    var round = 0
    while (hints.none { hint -> hint.names.lastOrNull() == name } && round < ROUNDS) {
        hints.addAll(poll(100.milliseconds).value())
        round += 1
    }
    return hints
}

private fun watcherOf(kind: WatcherKind, root: Path): Watcher {
    val real = root.toRealPath()
    val watchRoot = WatchRoot(path = root.toHostPath(), realPath = real.toString()) { true }
    val opened = NativeApis.watchers().open(kind, watchRoot)
    return checkNotNull(opened.value())
}

class NativePlatformTest : FunSpec({
    context("the confined handles of Windows").config(enabledIf = { Disks.isWindows }) {
        test("write, read, list, move, lock and delete below the root") {
            val root = Disks.temporary("katalog-windows")
            val host = Disks.host(root, HostOptions(isOwnerOnly = true))

            host.write(listOf(NOTES), HELLO.encodeToByteArray()).value()
            host.createDirectory(listOf(INNER)).value()
            host.move(from = listOf(NOTES), to = listOf(INNER, NOTES), replaces = false).value()

            val inner = root.resolve(INNER)
            inner.resolve(NOTES).readText() shouldBe HELLO
            Disks.text(host, INNER, NOTES).value() shouldBe HELLO
            Disks.names(host, INNER) shouldBe listOf(NOTES)
            host.stat(listOf(INNER)).value().kind shouldBe NodeKind.Directory
            val lock = host.locked(NOTES, LockMode.Exclusive, 1.seconds).value()
            lock.close()
            host.delete(listOf(INNER, NOTES)).value()
            host.delete(listOf(INNER)).value()
            Disks.count(root) shouldBe 1
            host.close()
        }
    }

    context("the native watchers").config(enabledIf = { Disks.isWindows || Disks.isMac }) {
        test("report a file created below the root") {
            val root = Disks.temporary("katalog-native-watch")
            val kind = WatcherKind.DirectoryChanges.takeIf { Disks.isWindows } ?: WatcherKind.FsEvents
            val watcher = watcherOf(kind, root)

            root.resolve(NOTES).writeText(HELLO)

            val hints = watcher.awaitHint(NOTES)

            hints.any { hint -> hint.names == listOf(NOTES) } shouldBe true
            watcher.close()
        }
    }
})
