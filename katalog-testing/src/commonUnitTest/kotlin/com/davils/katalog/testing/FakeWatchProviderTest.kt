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

package com.davils.katalog.testing

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.core.provider.ProviderResult
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList

private val HINT: ProviderHint = ProviderHint.Touched(RelativePath.parse("a.md"))
private val REFUSED: FileFailure = FileFailure.Unavailable("no watch")
private const val STARTS: Int = 3

private suspend fun FakeWatchProvider.started(): ProviderResult.Success<Flow<ProviderHint>> =
    watch().shouldBeInstanceOf<ProviderResult.Success<Flow<ProviderHint>>>()

class FakeWatchProviderTest : FunSpec({
    context("a fake watch") {
        test("fails a start on request and hands out the hints it is given") {
            val fake = FakeWatchProvider()
            fake.emit(HINT) shouldBe false
            fake.isWatching shouldBe false
            fake.failNextStart(REFUSED)
            fake.watch() shouldBe ProviderResult.Failure(REFUSED)
            val hints = fake.started().value
            fake.isWatching shouldBe true
            fake.emit(HINT) shouldBe true
            fake.end()
            hints.toList() shouldBe listOf(HINT)
            fake.isWatching shouldBe false
            fake.end()
        }

        test("ends a watch with a failure") {
            val fake = FakeWatchProvider()
            val hints = fake.started().value
            fake.fail(IllegalStateException("watch broke"))
            shouldThrow<IllegalStateException> { hints.toList() }
            fake.fail(IllegalStateException("nothing to break"))
            val again = fake.started().value
            fake.emit(HINT) shouldBe true
            fake.end()
            again.toList() shouldBe listOf(HINT)
            fake.watch().shouldBeInstanceOf<ProviderResult.Success<*>>()
            fake.starts shouldBe STARTS
            fake.toString() shouldBe "FakeWatchProvider(starts=3)"
        }
    }
})
