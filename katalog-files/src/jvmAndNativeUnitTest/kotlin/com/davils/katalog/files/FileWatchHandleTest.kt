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

import com.davils.katalog.files.internal.disk.FakeWatch
import com.davils.katalog.files.internal.disk.Raw
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import kotlinx.coroutines.flow.toList

class FileWatchHandleTest : FunSpec({
    val files = files()
    val path = FilePath.parse("watched", files.style)

    context("collecting events") {
        test("skips empty batches and ends with the failure of the watch") {
            val created = WatchEvent.Created(path.resolve("a"))
            val handle = FakeWatch(listOf(Raw.Ok(emptyList()), Raw.Ok(listOf(created))))
            val watch = FileWatch(path = path, isRecursive = false, files = files, handle = handle)

            watch.events().toList() shouldContainExactly listOf(created)
            watch.close()
        }
    }
})
