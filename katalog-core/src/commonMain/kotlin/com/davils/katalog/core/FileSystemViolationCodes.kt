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

package com.davils.katalog.core

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes that the validation of the builders of a file system reports.
 *
 * Every code is a stable name in the `katalog.core` namespace. No violation shows a path or a name of an
 * entry; patterns and roles appear escaped.
 *
 * @since 1.0.0
 */
public object FileSystemViolationCodes {
    /**
     * A limit lies outside its range, between one and its `HARD_*` ceiling of `FileSystemLimits`.
     *
     * @since 1.0.0
     */
    public val INVALID_LIMIT: ViolationCode = ViolationCode("katalog.core.invalid-limit")

    /**
     * A setting of the file system, such as the size of a chunk, the buffer of the changes or a parallelism, lies
     * outside its range.
     *
     * @since 1.0.0
     */
    public val INVALID_SETTING: ViolationCode = ViolationCode("katalog.core.invalid-setting")

    /**
     * A duration, such as a timeout, the window of the hints of a watcher or a delay of its backoff, is not positive,
     * not finite or longer than `FileSystemLimits.HARD_TIMEOUT`.
     *
     * @since 1.0.0
     */
    public val INVALID_DURATION: ViolationCode = ViolationCode("katalog.core.invalid-duration")

    /**
     * A pattern of an access or an ignore rule is no glob under the case sensitivity of its mount.
     *
     * @since 1.0.0
     */
    public val INVALID_GLOB: ViolationCode = ViolationCode("katalog.core.invalid-glob")

    /**
     * A name of an ignore rule is no single name of a path.
     *
     * @since 1.0.0
     */
    public val INVALID_NAME: ViolationCode = ViolationCode("katalog.core.invalid-name")

    /**
     * A role of an access rule is blank or longer than `FileSystemLimits.MAX_ROLE_LENGTH`.
     *
     * @since 1.0.0
     */
    public val INVALID_ROLE: ViolationCode = ViolationCode("katalog.core.invalid-role")

    /**
     * A declaration holds more rules, mounts or openers than `FileSystemLimits` allows.
     *
     * @since 1.0.0
     */
    public val TOO_MANY: ViolationCode = ViolationCode("katalog.core.too-many")

    /**
     * An access rule repeats an earlier one; a warning.
     *
     * @since 1.0.0
     */
    public val DUPLICATE_RULE: ViolationCode = ViolationCode("katalog.core.duplicate-rule")

    /**
     * An allow rule can never apply, because a deny rule for the same pattern, subject and operations comes before
     * it; a warning.
     *
     * @since 1.0.0
     */
    public val SHADOWED_RULE: ViolationCode = ViolationCode("katalog.core.shadowed-rule")

    /**
     * A mount has neither a provider nor an archive.
     *
     * @since 1.0.0
     */
    public val MISSING_SOURCE: ViolationCode = ViolationCode("katalog.core.missing-source")

    /**
     * A mount has both a provider and an archive.
     *
     * @since 1.0.0
     */
    public val AMBIGUOUS_SOURCE: ViolationCode = ViolationCode("katalog.core.ambiguous-source")

    /**
     * The archive of a mount lies in the mount itself, or names a root.
     *
     * @since 1.0.0
     */
    public val INVALID_ARCHIVE: ViolationCode = ViolationCode("katalog.core.invalid-archive")
}
