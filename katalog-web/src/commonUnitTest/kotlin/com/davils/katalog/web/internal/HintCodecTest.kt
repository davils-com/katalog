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

package com.davils.katalog.web.internal

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val DOCS: String = "docs/readme.md"
private const val OTHER: String = "other.md"
private const val MODIFIED: String = "modified"
private const val MOVED: String = "moved"

private val docs: RelativePath = RelativePath.parse(DOCS)
private val other: RelativePath = RelativePath.parse(OTHER)

class HintCodecTest : FunSpec({
    context("a broadcast hint") {
        test("round-trips every kind") {
            listOf(
                ProviderHint.Touched(docs),
                ProviderHint.Touched(RelativePath.EMPTY),
                ProviderHint.Resync(docs, isRecursive = true),
                ProviderHint.Resync(docs, isRecursive = false),
                ProviderHint.Moved(from = docs, to = other),
            ).forEach { hint -> HintCodec.decoded(HintCodec.encoded(hint)) shouldBe hint }
        }

        test("ignores malformed messages") {
            val malformed = listOf(
                "", "X$DOCS", "T../x", "Ta//b", "R../x", "r../x", "M$DOCS", "M$DOCS\n$OTHER\n$OTHER",
                "M$DOCS\n$OTHER\n../x",
            )

            malformed.forEach { message -> HintCodec.decoded(message) shouldBe null }
        }

        test("never fails on any message") {
            checkAll(Arb.string()) { message -> HintCodec.decoded(message) }
        }
    }

    context("an observed change") {
        test("becomes a touch, a move or a resynchronization") {
            HintCodec.observed(
                ObservedChange(type = MODIFIED, path = DOCS, movedFrom = null),
            ) shouldBe ProviderHint.Touched(docs)
            HintCodec.observed(
                ObservedChange(type = "appeared", path = "", movedFrom = null),
            ) shouldBe ProviderHint.Touched(RelativePath.EMPTY)
            HintCodec.observed(
                ObservedChange(type = "disappeared", path = DOCS, movedFrom = null),
            ) shouldBe ProviderHint.Touched(docs)
            HintCodec.observed(
                ObservedChange(type = MOVED, path = OTHER, movedFrom = DOCS),
            ) shouldBe ProviderHint.Moved(from = docs, to = other)
            HintCodec.observed(
                ObservedChange(type = MOVED, path = OTHER, movedFrom = null),
            ) shouldBe HintCodec.RESYNC_ALL
            HintCodec.observed(
                ObservedChange(type = MOVED, path = null, movedFrom = DOCS),
            ) shouldBe HintCodec.RESYNC_ALL
            HintCodec.observed(
                ObservedChange(type = "errored", path = DOCS, movedFrom = null),
            ) shouldBe HintCodec.RESYNC_ALL
            HintCodec.observed(
                ObservedChange(type = MODIFIED, path = null, movedFrom = null),
            ) shouldBe HintCodec.RESYNC_ALL
            HintCodec.observed(
                ObservedChange(type = MODIFIED, path = "../x", movedFrom = null),
            ) shouldBe HintCodec.RESYNC_ALL
        }
    }
})
