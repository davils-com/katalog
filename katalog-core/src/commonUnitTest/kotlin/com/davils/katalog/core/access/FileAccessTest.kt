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

package com.davils.katalog.core.access

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Path
import com.davils.kore.core.principal.principal
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf

private val SECRET: Path = Path.parse("memory://secret/key")
private val PUBLIC: Path = Path.parse("memory://public/readme.md")
private const val SECRETS: String = "secret/**"
private const val ADMIN: String = "admin"

private fun access(block: FileAccessBuilder.() -> Unit): FileAccess {
    val builder = FileAccessBuilder()
    builder.block()
    return builder.build()
}

private fun codesOf(block: FileAccessBuilder.() -> Unit): List<String> {
    val builder = FileAccessBuilder()
    builder.block()
    return builder.validate().violations.map { violation -> violation.code.value }
}

class FileAccessTest : FunSpec({
    context("deciding") {
        test("allows everything without rules") {
            FileAccess.ALLOW_ALL.refusal(SECRET, FileOperation.Delete, principal = null) shouldBe null
            FileAccess.ALLOW_ALL.rules shouldBe emptyList()
        }

        test("lets a deny rule win over an allow rule") {
            val rules = access {
                allow("**")
                deny(SECRETS, FileOperation.Read)
            }
            rules.refusal(SECRET, FileOperation.Read, principal = null).shouldBeInstanceOf<AccessRefusal.DeniedByRule>()
            rules.refusal(SECRET, FileOperation.Write, principal = null) shouldBe null
            rules.refusal(PUBLIC, FileOperation.Read, principal = null) shouldBe null
        }

        test("denies what no rule allows when told to") {
            val rules = access {
                isAllowedByDefault = false
                allow("public/**", FileOperation.Read, FileOperation.List)
            }
            rules.refusal(PUBLIC, FileOperation.Read, principal = null) shouldBe null
            rules.refusal(PUBLIC, FileOperation.Write, principal = null) shouldBe AccessRefusal.NoMatchingAllow
            rules.refusal(SECRET, FileOperation.Read, principal = null) shouldBe AccessRefusal.NoMatchingAllow
        }

        test("applies the rules of a role to its principals only") {
            val rules = access {
                isAllowedByDefault = false
                role(ADMIN) {
                    allow("**")
                    deny("secret/key", FileOperation.Delete)
                }
            }
            val admin = principal("ada", ADMIN)
            rules.refusal(SECRET, FileOperation.Read, admin) shouldBe null
            rules.refusal(SECRET, FileOperation.Delete, admin).shouldBeInstanceOf<AccessRefusal.DeniedByRule>()
            rules.refusal(SECRET, FileOperation.Read, principal("bob")) shouldBe AccessRefusal.NoMatchingAllow
            rules.refusal(SECRET, FileOperation.Read, principal = null) shouldBe AccessRefusal.NoMatchingAllow
        }

        test("cannot be passed by letter case on a mount that ignores it") {
            val rules = access { deny(SECRETS) }
            val shouted = Path.parse("memory://SECRET/key")
            rules.refusal(
                path = shouted,
                operation = FileOperation.Read,
                principal = null,
                sensitivity = CaseSensitivity.Sensitive,
            ) shouldBe null
            val refused = rules.refusal(
                path = shouted,
                operation = FileOperation.Read,
                principal = null,
                sensitivity = CaseSensitivity.Insensitive,
            )
            refused.shouldBeInstanceOf<AccessRefusal.DeniedByRule>()
            val composed = Path.parse("memory://Café/x")
            val denyCafe = access { deny("café/**") }
            val refused2 = denyCafe.refusal(
                path = composed,
                operation = FileOperation.Read,
                principal = null,
                sensitivity = CaseSensitivity.InsensitiveNormalized,
            )
            refused2.shouldBeInstanceOf<AccessRefusal.DeniedByRule>()
        }

        test("fails closed where a pattern is no glob under the sensitivity of the mount") {
            val rules = access { allow("[Z-a]") }
            rules.refusal(
                path = PUBLIC,
                operation = FileOperation.Read,
                principal = null,
                sensitivity = CaseSensitivity.Insensitive,
            ) shouldBe AccessRefusal.NoMatchingAllow
        }
    }

    context("validating") {
        test("reports an invalid glob, a blank role and too many rules") {
            codesOf { allow("{") } shouldContain FileSystemViolationCodes.INVALID_GLOB.value
            codesOf { role(" ") { allow("**") } } shouldContain FileSystemViolationCodes.INVALID_ROLE.value
            codesOf {
                role("r".repeat(FileSystemLimits.MAX_ROLE_LENGTH + 1)) { allow("**") }
            } shouldContain FileSystemViolationCodes.INVALID_ROLE.value
            codesOf {
                repeat(FileSystemLimits.MAX_ACCESS_RULES + 1) { index -> allow("a$index") }
            } shouldContain FileSystemViolationCodes.TOO_MANY.value
            codesOf { repeat(FileSystemLimits.MAX_ACCESS_RULES) { index -> allow("a$index") } } shouldBe emptyList()
            shouldThrow<ValidationException> { access { deny("[") } }
        }

        test("warns about a repeated and a shadowed rule") {
            codesOf {
                allow("a")
                allow("a")
            } shouldContain FileSystemViolationCodes.DUPLICATE_RULE.value
            codesOf {
                deny("a")
                allow("a", FileOperation.Read)
            } shouldContain FileSystemViolationCodes.SHADOWED_RULE.value
            codesOf {
                allow("a")
                deny("a")
                deny("b")
                deny("b", FileOperation.Read)
                deny("c", FileOperation.Read)
                allow("d")
                deny("e", FileOperation.Read)
                allow("e")
            } shouldBe emptyList()
        }

        test("is a value that shows no pattern") {
            val rules = access { deny(SECRETS) }
            rules shouldBe access { deny(SECRETS) }
            rules.hashCode() shouldBe access { deny(SECRETS) }.hashCode()
            rules.toString() shouldBe "FileAccess(rules=1, isAllowedByDefault=true)"
            rules.rules.single().toString() shouldNotContain "\u0000"
            rules.rules.single() shouldBe access { deny(SECRETS) }.rules.single()
            val same = access { deny(SECRETS) }
            rules.rules.single().hashCode() shouldBe same.rules.single().hashCode()
            AccessRefusal.DeniedByRule("a‮", AccessSubject.Role("r‮")).toString() shouldNotContain "‮"
            AccessSubject.Role(ADMIN) shouldBe AccessSubject.Role(ADMIN)
            AccessSubject.Role(ADMIN).hashCode() shouldBe AccessSubject.Role(ADMIN).hashCode()
            val values = listOf(
                AccessSubject.Anyone,
                AccessRefusal.ReadOnlyMount,
                AccessRefusal.NoMatchingAllow,
                AccessRefusal.ReservedName,
            )
            values.map { value -> value.toString() } shouldBe listOf(
                "Anyone",
                "ReadOnlyMount",
                "NoMatchingAllow",
                "ReservedName",
            )
            val denied = AccessRefusal.DeniedByRule("a", AccessSubject.Anyone)
            denied.hashCode() shouldBe AccessRefusal.DeniedByRule("a", AccessSubject.Anyone).hashCode()
        }
    }
})
