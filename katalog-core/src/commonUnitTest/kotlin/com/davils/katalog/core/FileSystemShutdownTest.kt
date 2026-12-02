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

package com.davils.katalog.core

import com.davils.katalog.core.fixture.usingFiles
import com.davils.knot.shutdown.shutdown
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class FileSystemShutdownTest : FunSpec({
    coroutineTestScope = true

    context("a shutdown") {
        test("closes the file system in the release phase") {
            usingFiles { files ->
                val stopping = shutdown(this) { fileSystem(files) }
                stopping.initiate().isClean shouldBe true
                files.isClosed shouldBe true
            }
        }
    }
})
