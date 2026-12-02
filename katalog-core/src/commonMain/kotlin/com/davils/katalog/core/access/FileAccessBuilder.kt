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

import com.davils.katalog.core.file.FileOperation
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares the [FileAccess] of a mount.
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class FileAccessBuilder internal constructor() : ValidatingBuilder<FileAccess>() {
    private val drafts: MutableList<RuleDraft> = mutableListOf()

    /**
     * Whether an operation no rule applies to is allowed; `true` by default. With `false`, only what an allow rule
     * names is allowed.
     *
     * @since 1.0.0
     */
    public var isAllowedByDefault: Boolean = true

    /**
     * Allows [operations], or every operation if none is named, on the paths [pattern] matches, for every caller.
     *
     * @param pattern a glob over the names below the root of the mount.
     * @param operations the operations; every operation if empty.
     * @since 1.0.0
     */
    public fun allow(pattern: String, vararg operations: FileOperation) {
        checkOpen()
        drafts += RuleDraft.of(
            pattern = pattern,
            operations = operations,
            effect = AccessEffect.Allow,
            subject = AccessSubject.Anyone,
        )
    }

    /**
     * Denies [operations], or every operation if none is named, on the paths [pattern] matches, for every caller.
     *
     * @param pattern a glob over the names below the root of the mount.
     * @param operations the operations; every operation if empty.
     * @since 1.0.0
     */
    public fun deny(pattern: String, vararg operations: FileOperation) {
        checkOpen()
        drafts += RuleDraft.of(
            pattern = pattern,
            operations = operations,
            effect = AccessEffect.Deny,
            subject = AccessSubject.Anyone,
        )
    }

    /**
     * Declares rules for callers whose principal has the role [name].
     *
     * @param name the role, not blank and at most `FileSystemLimits.MAX_ROLE_LENGTH` characters.
     * @param block declares the rules.
     * @since 1.0.0
     */
    public fun role(name: String, block: RoleAccessBuilder.() -> Unit) {
        checkOpen()
        val builder = RoleAccessBuilder(name)
        builder.block()
        drafts += builder.drafts
    }

    override fun assemble(): FileAccess = FileAccess(isAllowedByDefault, drafts)
}
