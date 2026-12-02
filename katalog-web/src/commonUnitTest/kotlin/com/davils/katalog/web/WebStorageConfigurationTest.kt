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

package com.davils.katalog.web

import com.davils.katalog.web.internal.fixture.FakeStorage
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.testing.HostileFragments
import com.davils.kore.testing.isSafeToShow
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val PREFIX: String = "inventory."

private fun refusalsOf(block: WebStorageBuilder.() -> Unit): List<String> {
    val failure = shouldThrow<ValidationException> {
        webStorage {
            prefix = PREFIX
            backend = FakeStorage()
            block()
        }
    }
    return failure.report.violations.map { violation -> violation.code.value }
}

class WebStorageConfigurationTest : FunSpec({
    context("the prefix") {
        test("is refused when empty, too long, starting with punctuation or outside the grammar") {
            val prefixes = listOf("", "-a", ".a", "a b", "ä.", "a/", "p".repeat(WebLimits.MAX_PREFIX_LENGTH + 1))

            prefixes.forEach { refused ->
                refusalsOf { prefix = refused } shouldContainExactly listOf(WebViolationCodes.INVALID_PREFIX.value)
            }
        }

        test("is accepted at the longest length") {
            val longest = "p".repeat(WebLimits.MAX_PREFIX_LENGTH)

            webStorage { prefix = longest }.configuration.prefix shouldBe longest
        }
    }

    context("the limits") {
        test("refuses values and key counts outside their ranges, all at once") {
            refusalsOf {
                maxValueLength = 0
                maxKeys = WebLimits.HARD_MAX_KEYS + 1
            } shouldContainExactly listOf(
                WebViolationCodes.VALUE_LENGTH_OUT_OF_RANGE.value,
                WebViolationCodes.KEY_COUNT_OUT_OF_RANGE.value,
            )
            refusalsOf {
                maxValueLength = WebLimits.HARD_MAX_VALUE_LENGTH + 1
                maxKeys = 0
            } shouldContainExactly listOf(
                WebViolationCodes.VALUE_LENGTH_OUT_OF_RANGE.value,
                WebViolationCodes.KEY_COUNT_OUT_OF_RANGE.value,
            )
        }

        test("accepts the hard ceilings") {
            val configuration = webStorage {
                prefix = PREFIX
                maxValueLength = WebLimits.HARD_MAX_VALUE_LENGTH
                maxKeys = WebLimits.HARD_MAX_KEYS
            }.configuration

            configuration.maxValueLength shouldBe WebLimits.HARD_MAX_VALUE_LENGTH
            configuration.maxKeys shouldBe WebLimits.HARD_MAX_KEYS
        }
    }

    context("the configuration") {
        test("is a value") {
            val first = webStorage { prefix = PREFIX }.configuration
            val second = webStorage { prefix = PREFIX }.configuration
            val session = webStorage(WebStorageArea.Session) { prefix = PREFIX }.configuration

            first shouldBe second
            first.hashCode() shouldBe second.hashCode()
            first shouldNotBe session
            first.equals(PREFIX) shouldBe false
            first.toString() shouldBe "WebStorageConfiguration(area=Local, prefix=\"$PREFIX\", maxValueLength=" +
                "${WebLimits.MAX_VALUE_LENGTH}, maxKeys=${WebLimits.MAX_KEYS})"
        }

        test("escapes a hostile prefix in its text") {
            HostileFragments.all.forEach { fragment ->
                val configuration = WebStorageConfiguration(
                    area = WebStorageArea.Local,
                    prefix = fragment,
                    maxValueLength = 1,
                    maxKeys = 1,
                )

                isSafeToShow(configuration.toString()) shouldBe true
            }
        }
    }
})
