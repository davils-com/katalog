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

package com.davils.katalog.local

import com.davils.katalog.directories.PathStyle
import com.davils.katalog.local.internal.host.fixture.posixRoot
import com.davils.katalog.local.internal.host.fixture.windowsRoot
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private fun codesOf(block: LocalProviderBuilder.() -> Unit): List<String> {
    val builder = LocalProviderBuilder()
    builder.style = PathStyle.Posix
    builder.root = posixRoot
    builder.block()
    return builder.validate().violations.map { violation -> violation.code.value }
}

private fun configurationOf(block: LocalProviderBuilder.() -> Unit = {}): LocalProviderConfiguration {
    val builder = LocalProviderBuilder()
    builder.style = PathStyle.Posix
    builder.root = posixRoot
    builder.block()
    return builder.build()
}

class LocalProviderBuilderTest : FunSpec({
    context("validating") {
        test("accepts a root in the style of the host and a grace from zero up to the ceiling") {
            codesOf {}.shouldBeEmpty()
            codesOf { stagingGrace = Duration.ZERO }.shouldBeEmpty()
            codesOf { stagingGrace = LocalLimits.MAX_STAGING_GRACE_HOURS.hours }.shouldBeEmpty()
        }

        test("refuses a missing root, a root of another style and a grace out of range") {
            codesOf { root = null } shouldBe listOf(LocalViolationCodes.MISSING_ROOT.value)
            codesOf { root = windowsRoot } shouldBe listOf(LocalViolationCodes.STYLE_MISMATCH.value)
            codesOf { stagingGrace = (-1).seconds } shouldBe listOf(LocalViolationCodes.INVALID_DURATION.value)
            val beyond = LocalLimits.MAX_STAGING_GRACE_HOURS.hours + 1.seconds
            codesOf { stagingGrace = beyond } shouldBe listOf(LocalViolationCodes.INVALID_DURATION.value)
        }

        test("names its codes below the namespace of the module") {
            LocalViolationCodes.MISSING_ROOT.value shouldBe "katalog.local.missing-root"
            LocalViolationCodes.STYLE_MISMATCH.value shouldStartWith "katalog.local."
            LocalViolationCodes.INVALID_DURATION.value shouldStartWith "katalog.local."
        }

        test("throws when a provider is declared without a root") {
            shouldThrow<ValidationException> { localProvider {} }
        }
    }

    context("a configuration") {
        test("equals another with the same facts and hides the root in its text") {
            val configuration = configurationOf()

            configuration shouldBe configurationOf()
            configuration.hashCode() shouldBe configurationOf().hashCode()
            configuration shouldNotBe configurationOf { durability = Durability.Fast }
            configuration shouldNotBe Any()
            configuration.root shouldBe posixRoot
            configuration.toString() shouldContain "durability=Durable"
            configuration.toString() shouldNotContain posixRoot.toString()
        }
    }

    context("a provider of the process") {
        test("opens nothing until it is used and hides its root in its text") {
            val root = mapOf(PathStyle.Posix to posixRoot, PathStyle.Windows to windowsRoot).getValue(PathStyle.current)
            val provider = localProvider { this.root = root }

            provider.isClosed shouldBe false
            provider.configuration.root shouldBe root
            provider.toString() shouldStartWith "LocalProvider(isClosed=false"
            provider.toString() shouldNotContain root.toString()
            provider.close()
            provider.isClosed shouldBe true
        }
    }
})
