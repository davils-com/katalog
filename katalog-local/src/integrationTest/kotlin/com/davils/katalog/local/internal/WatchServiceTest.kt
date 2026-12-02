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
import com.davils.katalog.local.LocalLimits
import com.davils.katalog.local.internal.fixture.Disks
import com.davils.katalog.local.internal.fixture.Disks.value
import com.davils.katalog.local.internal.watch.JdkWatchServiceApi
import com.davils.katalog.local.internal.watch.JdkWatcher
import com.davils.katalog.local.internal.watch.WatchCoverage
import com.davils.katalog.local.internal.watch.WatchHint
import com.davils.katalog.local.internal.watch.WatchKind
import com.davils.katalog.local.internal.watch.Watcher
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds

private const val ROUNDS: Int = 100
private const val EXISTING: String = "existing"
private const val FRESH: String = "fresh"
private const val A_TXT: String = "a.txt"
private const val B_TXT: String = "b.txt"

private fun Watcher.collect(names: List<String>): List<WatchHint> {
    val hints = ArrayList<WatchHint>()
    var round = 0
    while (hints.none { hint -> hint.names == names } && round < ROUNDS) {
        hints.addAll(poll(100.milliseconds).value())
        round += 1
    }
    return hints
}

private fun watcherOf(root: Path, cap: Int = LocalLimits.MAX_WATCHED_DIRECTORIES): JdkWatcher {
    val api = JdkWatchServiceApi.open(root).value()
    return JdkWatcher.start(api, cap, PathStyle.Posix).value()
}

class WatchServiceTest : FunSpec({
    context("the watch service of the JDK").config(enabledIf = { Disks.isLinux }) {
        test("reports created files and watches new directories") {
            val root = Disks.temporary("katalog-watch")
            Files.createDirectory(root.resolve(EXISTING))
            val watcher = watcherOf(root)

            val existing = root.resolve(EXISTING)
            val fresh = root.resolve(FRESH)
            existing.resolve(A_TXT).writeText(A_TXT)
            val first = watcher.collect(listOf(EXISTING, A_TXT))
            Files.createDirectory(fresh)
            val second = watcher.collect(listOf(FRESH))
            fresh.resolve(B_TXT).writeText(B_TXT)
            val third = watcher.collect(listOf(FRESH, B_TXT))

            first shouldContain WatchHint(WatchKind.Created, listOf(EXISTING, A_TXT), isDirectory = false)
            second shouldContain WatchHint(WatchKind.Created, listOf(FRESH), isDirectory = true)
            third shouldContain WatchHint(WatchKind.Created, listOf(FRESH, B_TXT), isDirectory = false)
            watcher.coverage shouldBe WatchCoverage.Full
            watcher.close()
        }

        test("reports partial coverage beyond its cap") {
            val root = Disks.temporary("katalog-watch-cap")
            Files.createDirectory(root.resolve(EXISTING))
            Files.createDirectory(root.resolve(FRESH))

            val watcher = watcherOf(root, cap = 2)

            watcher.coverage shouldBe WatchCoverage.Partial
            watcher.close()
        }
    }
})
