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

import com.davils.katalog.web.WebLimits
import com.davils.kore.testing.HostileFragments
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val NAMESPACE: String = "katalog.web:"
private const val RESOURCE: String = "settings.yaml"
private const val SMILE: String = "😀"
private const val LATIN1_LIMIT: Int = 255
private const val MAX_BYTES: Int = 64

class NamesTest : FunSpec({
    context("the name of an entry of the origin private file system") {
        test("accepts ordinary names, Unicode and the longest name") {
            listOf(RESOURCE, "Übersicht", "a b", SMILE, ".hidden", "n".repeat(WebLimits.MAX_ENTRY_NAME_LENGTH))
                .forEach { name -> OpfsNames.isValid(name) shouldBe true }
        }

        test("refuses empty, dot, separated, controlled, overlong and broken names") {
            listOf(
                "",
                ".",
                "..",
                "a/b",
                """a\b""",
                "a\u0000b",
                "a\nb",
                "a\u007Fb",
                "n".repeat(WebLimits.MAX_ENTRY_NAME_LENGTH + 1),
                HostileFragments.LONE_HIGH_SURROGATE,
                HostileFragments.LONE_LOW_SURROGATE,
                "a${HostileFragments.LONE_HIGH_SURROGATE}b",
            ).forEach { name -> OpfsNames.isValid(name) shouldBe false }
        }

        test("never accepts a separator or a lone surrogate") {
            checkAll(Arb.string(maxSize = WebLimits.MAX_ENTRY_NAME_LENGTH)) { name ->
                val isValid = OpfsNames.isValid(name)
                val hasSeparator = '/' in name || '\\' in name

                if (hasSeparator) isValid shouldBe false
                if (isValid) Utf16.isWellFormed(name) shouldBe true
            }
        }
    }

    context("the name of a lock or a channel") {
        test("joins the namespace and the resource") {
            LockNames.of(namespace = NAMESPACE, resource = RESOURCE) shouldBe "$NAMESPACE$RESOURCE"
        }

        test("refuses an invalid namespace, an empty or broken resource and an overlong name") {
            LockNames.of(namespace = "-reserved", resource = RESOURCE) shouldBe null
            LockNames.of(namespace = NAMESPACE, resource = "") shouldBe null
            LockNames.of(namespace = NAMESPACE, resource = HostileFragments.LONE_LOW_SURROGATE) shouldBe null
            LockNames.of(namespace = NAMESPACE, resource = "r".repeat(WebLimits.MAX_LOCK_NAME_LENGTH)) shouldBe null
        }

        test("accepts the longest name") {
            val resource = "r".repeat(WebLimits.MAX_LOCK_NAME_LENGTH - NAMESPACE.length)

            LockNames.of(namespace = NAMESPACE, resource = resource)?.length shouldBe WebLimits.MAX_LOCK_NAME_LENGTH
        }
    }

    context("the Latin-1 text that carries bytes across the boundary") {
        test("round-trips every byte") {
            val every = ByteArray(LATIN1_LIMIT + 1) { index -> index.toByte() }

            Latin1.decoded(Latin1.encoded(bytes = every, from = 0, until = every.size)) shouldBe every
        }

        test("encodes a range only") {
            val bytes = byteArrayOf(1, 2, 3)

            Latin1.decoded(Latin1.encoded(bytes = bytes, from = 1, until = 2)) shouldBe byteArrayOf(2)
        }

        test("refuses a character beyond Latin-1") {
            Latin1.decoded("a${'Ā'}") shouldBe null
        }

        test("round-trips any bytes") {
            checkAll(Arb.byteArray(Arb.int(0..MAX_BYTES), Arb.byte())) { bytes ->
                Latin1.decoded(Latin1.encoded(bytes = bytes, from = 0, until = bytes.size)) shouldBe bytes
            }
        }
    }
})
