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

package com.davils.katalog.files.internal.posix

import com.davils.katalog.files.FilePath
import com.davils.katalog.files.PathStyle
import com.davils.katalog.files.WatchEvent
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DIRECTORY: String = "/watched/"
private const val NAME: String = "a.txt"
private const val HOSTILE: String = "a\u0000b"

class WatchRecordsTest : FunSpec({
    context("turning a record of inotify into an event") {
        val path = FilePath.parse("/watched/a.txt", PathStyle.Posix)

        test("names the child of the watched directory") {
            WatchRecords.created(directory = DIRECTORY, name = NAME) shouldBe WatchEvent.Created(path)
            WatchRecords.deleted(directory = DIRECTORY, name = NAME) shouldBe WatchEvent.Deleted(path)
            WatchRecords.modified(directory = DIRECTORY, name = NAME) shouldBe WatchEvent.Modified(path)
            WatchRecords.overflow(DIRECTORY) shouldBe WatchEvent.Overflow(FilePath.parse("/watched", PathStyle.Posix))
        }

        test("drops a name that is no path") {
            WatchRecords.created(directory = DIRECTORY, name = HOSTILE) shouldBe null
            WatchRecords.deleted(directory = DIRECTORY, name = HOSTILE) shouldBe null
            WatchRecords.modified(directory = DIRECTORY, name = HOSTILE) shouldBe null
            WatchRecords.overflow(HOSTILE) shouldBe null
        }
    }
})
