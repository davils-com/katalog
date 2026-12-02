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

import com.davils.katalog.core.path.RelativePath
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.testing.isSafeToShow
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val ROOT: String = "inventory/files"
private const val USED: Long = 2
private const val QUOTA: Long = 5

private fun refusalsOf(block: OpfsProviderBuilder.() -> Unit): List<String> {
    val failure = shouldThrow<ValidationException> { opfsProvider(block) }
    return failure.report.violations.map { violation -> violation.code.value }
}

class OpfsProviderConfigurationTest : FunSpec({
    context("the root") {
        test("is refused with a reserved, an invalid or too many names") {
            listOf(
                RelativePath.parse(".katalog-cache"),
                RelativePath.parse("""a\b"""),
                RelativePath.of(List(WebLimits.MAX_DEPTH + 1) { "d" }),
            ).forEach { refused ->
                refusalsOf { root = refused } shouldContainExactly listOf(WebViolationCodes.INVALID_ROOT.value)
            }
        }

        test("is accepted at the deepest path") {
            val deepest = RelativePath.of(List(WebLimits.MAX_DEPTH) { "d" })

            opfsProvider { root = deepest }.configuration.root shouldBe deepest
        }
    }

    context("the namespace") {
        test("is refused outside the grammar of a prefix") {
            listOf("", "-locks", "a b").forEach { refused ->
                refusalsOf { namespace = refused } shouldContainExactly
                    listOf(WebViolationCodes.INVALID_NAMESPACE.value)
            }
        }
    }

    context("the configuration") {
        test("is a value with safe text") {
            val first = opfsProvider { root = RelativePath.parse(ROOT) }.configuration
            val second = opfsProvider { root = RelativePath.parse(ROOT) }.configuration
            val silent = opfsProvider {
                root = RelativePath.parse(ROOT)
                isBroadcasting = false
            }.configuration

            first shouldBe second
            first.hashCode() shouldBe second.hashCode()
            first shouldNotBe silent
            first.equals(ROOT) shouldBe false
            first.namespace shouldBe OpfsProviderBuilder.DEFAULT_NAMESPACE
            first.isObserving shouldBe true
            first.toString() shouldBe """OpfsProviderConfiguration(root="$ROOT", namespace="katalog.opfs:", """ +
                "isBroadcasting=true, isObserving=true)"
            isSafeToShow(first.toString()) shouldBe true
        }
    }

    context("the usage") {
        test("is a value that knows what is left") {
            val usage = OpfsUsage(usedBytes = USED, quotaBytes = QUOTA)

            usage.remainingBytes() shouldBe QUOTA - USED
            OpfsUsage(usedBytes = QUOTA, quotaBytes = USED).remainingBytes() shouldBe 0
            usage shouldBe OpfsUsage(usedBytes = USED, quotaBytes = QUOTA)
            usage.hashCode() shouldBe OpfsUsage(usedBytes = USED, quotaBytes = QUOTA).hashCode()
            usage.equals(ROOT) shouldBe false
            usage.toString() shouldBe "OpfsUsage(usedBytes=$USED, quotaBytes=$QUOTA)"
        }
    }
})
