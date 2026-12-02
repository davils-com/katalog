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

package com.davils.katalog.archive

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes that the validation of an [ZipLimitsBuilder] reports.
 *
 * Every code is a stable name in the `katalog.archive` namespace.
 *
 * @since 1.0.0
 */
public object ArchiveViolationCodes {
    /**
     * A limit is zero or negative; reported under the name of the limit, such as `maxNameLength`.
     *
     * @since 1.0.0
     */
    public val NOT_POSITIVE: ViolationCode = ViolationCode("katalog.archive.not-positive")

    /**
     * A limit lies above its hard ceiling, such as [ZipLimits.HARD_MAX_NAME_LENGTH]; reported under the name of the
     * limit.
     *
     * @since 1.0.0
     */
    public val ABOVE_CEILING: ViolationCode = ViolationCode("katalog.archive.above-ceiling")

    /**
     * Two limits contradict each other: a segment longer than a name, an entry held in memory larger than an entry or
     * an
     * entry larger than everything an archive may inflate; reported under the smaller limit.
     *
     * @since 1.0.0
     */
    public val INCONSISTENT_LIMITS: ViolationCode = ViolationCode("katalog.archive.inconsistent-limits")
}
