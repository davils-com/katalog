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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.core.access

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.CaseSensitivity
import com.davils.katalog.core.path.Glob
import com.davils.katalog.core.path.Path
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.principal.Principal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * The access rules of a mount: which operations which callers may perform on which paths.
 *
 * A rule applies when its pattern matches the names of the path below the root of the mount, its operations hold the
 * operation and its subject concerns the principal of the caller, the principal of Kore that `currentPrincipal()`
 * gives in the coroutine of the call. A deny rule that applies always wins; without any rule that applies, the
 * operation is allowed if [isAllowedByDefault]. Patterns match under the case sensitivity of the mount, so a rule
 * cannot be passed by writing a name in other letter case on a mount that ignores case.
 *
 * Checking runs before the provider is called, at most [FileSystemLimits.MAX_ACCESS_RULES] rules at a time. An
 * access declaration is immutable and safe to share between threads.
 *
 * @property isAllowedByDefault whether an operation no rule applies to is allowed.
 * @since 1.0.0
 */
public class FileAccess internal constructor(
    public val isAllowedByDefault: Boolean,
    drafts: List<RuleDraft>,
) : Validatable {
    private val drafts: List<RuleDraft> = drafts.toList()
    private val facts: List<Any> get() = listOf(isAllowedByDefault, drafts)
    private val compiled: Map<CaseSensitivity, List<AccessRule>?> =
        CaseSensitivity.entries.associateWith { sensitivity -> rulesUnder(sensitivity) }

    /**
     * The rules, in the order they were declared, with patterns that compare names exactly; empty if a pattern is
     * invalid, which the validation reports.
     *
     * @since 1.0.0
     */
    public val rules: List<AccessRule> = compiled[CaseSensitivity.Sensitive].orEmpty().immutableList()

    /**
     * Returns why the caller with [principal] may not perform [operation] on [path] on a mount with [sensitivity],
     * or `null` if it may.
     *
     * @param path the path the operation targets.
     * @param operation the operation.
     * @param principal the principal of the caller, or `null` for a caller without one.
     * @param sensitivity the case sensitivity of the mount; [CaseSensitivity.Sensitive] by default.
     * @return the refusal, or `null`.
     * @since 1.0.0
     */
    public fun refusal(
        path: Path,
        operation: FileOperation,
        principal: Principal?,
        sensitivity: CaseSensitivity = CaseSensitivity.Sensitive,
    ): AccessRefusal? {
        val rules = compiled[sensitivity] ?: return AccessRefusal.NoMatchingAllow
        val applicable = rules.filter { rule -> rule.appliesTo(path, operation, principal) }
        val denied = applicable.firstOrNull { rule -> rule.effect == AccessEffect.Deny }
        return denied?.let { rule -> AccessRefusal.DeniedByRule(rule.pattern.pattern, rule.subject) }
            ?: AccessRefusal.NoMatchingAllow.takeIf { applicable.isEmpty() && !isAllowedByDefault }
    }

    internal fun isValidUnder(sensitivity: CaseSensitivity): Boolean = compiled[sensitivity] != null

    override fun ValidationScope.validate() {
        if (drafts.size > FileSystemLimits.MAX_ACCESS_RULES) {
            fail(
                ::rules,
                "holds more than ${FileSystemLimits.MAX_ACCESS_RULES} rules",
                FileSystemViolationCodes.TOO_MANY,
            )
        }
        drafts.forEachIndexed { index, draft -> checkDraft(index, draft) }
    }

    override fun equals(other: Any?): Boolean = other is FileAccess && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "FileAccess(rules=${drafts.size}, isAllowedByDefault=$isAllowedByDefault)"

    private fun rulesUnder(sensitivity: CaseSensitivity): List<AccessRule>? {
        val rules = drafts.map { draft ->
            val glob = Glob.parseOrNull(draft.pattern, sensitivity) ?: return null
            AccessRule(pattern = glob, operations = draft.operations, effect = draft.effect, subject = draft.subject)
        }
        return rules
    }

    private fun ValidationScope.checkDraft(index: Int, draft: RuleDraft) {
        within(::rules) {
            val problem = Glob.problemOf(draft.pattern)
            if (problem != null) {
                fail(
                    "[$index] has the pattern ${SafeText.quoted(draft.pattern)}, which is no glob: $problem",
                    FileSystemViolationCodes.INVALID_GLOB,
                )
            }
            val role = (draft.subject as? AccessSubject.Role)?.name
            if (role != null && (role.isBlank() || role.length > FileSystemLimits.MAX_ROLE_LENGTH)) {
                fail("[$index] names a blank or too long role", FileSystemViolationCodes.INVALID_ROLE)
            }
            if (drafts.indexOf(
                    draft,
                ) != index
            ) {
                warn("[$index] repeats an earlier rule", FileSystemViolationCodes.DUPLICATE_RULE)
            }
            if (drafts.take(index).any { earlier -> shadows(earlier, draft) }) {
                warn("[$index] is shadowed by an earlier deny rule", FileSystemViolationCodes.SHADOWED_RULE)
            }
        }
    }

    private fun shadows(earlier: RuleDraft, draft: RuleDraft): Boolean {
        val isOpposite = earlier.effect == AccessEffect.Deny && draft.effect == AccessEffect.Allow
        val isSame = listOf(earlier.pattern, earlier.subject) == listOf(draft.pattern, draft.subject)
        return isOpposite && isSame && earlier.operations.containsAll(draft.operations)
    }

    private fun AccessRule.appliesTo(path: Path, operation: FileOperation, principal: Principal?): Boolean =
        operation in operations && concerns(subject, principal) && pattern.matches(path)

    private fun concerns(subject: AccessSubject, principal: Principal?): Boolean = when (subject) {
        AccessSubject.Anyone -> true
        is AccessSubject.Role -> principal?.hasRole(subject.name) == true
    }

    /**
     * Holds the access that allows everything.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The access without rules that allows every operation.
         *
         * @since 1.0.0
         */
        public val ALLOW_ALL: FileAccess = FileAccess(isAllowedByDefault = true, drafts = emptyList())
    }
}
