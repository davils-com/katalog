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

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class RawTest : FunSpec({
    context("naming a failure") {
        test("turns a success into a generic failure") {
            Raw.Ok(1).failure().error shouldBe FileError.Failed
        }

        test("keeps a failure") {
            FileError.NotFound
                .failed()
                .failure()
                .error shouldBe FileError.NotFound
        }
    }

    context("recovering from an entry that vanished") {
        test("falls back for an entry that is missing or no directory any more") {
            val missing = FileError.NotFound.failed()
            val replaced = FileError.NotDirectory.failed()

            missing.recoverVanished { done }.errorOrNull() shouldBe null
            replaced.recoverVanished { done }.errorOrNull() shouldBe null
        }

        test("keeps a success and every other failure") {
            val limited = FileError.LimitExceeded.failed()
            val kept = Raw.Ok(1).recoverVanished { Raw.Ok(2) }

            limited.recoverVanished { done }.errorOrNull() shouldBe FileError.LimitExceeded
            kept.valueOrNull() shouldBe 1
        }
    }
})
