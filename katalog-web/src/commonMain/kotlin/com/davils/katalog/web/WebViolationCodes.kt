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

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes that the validation of a [WebStorageBuilder] and of an [OpfsProviderBuilder] reports.
 *
 * Every code is a stable name in the `katalog.web` namespace.
 *
 * @since 1.0.0
 */
public object WebViolationCodes {
    /**
     * The prefix is empty, longer than [WebLimits.MAX_PREFIX_LENGTH], does not start with an ASCII letter or digit or
     * contains a character outside the grammar of keys; reported under `prefix`.
     *
     * @since 1.0.0
     */
    public val INVALID_PREFIX: ViolationCode = ViolationCode("katalog.web.invalid-prefix")

    /**
     * The longest value is not between 1 and [WebLimits.HARD_MAX_VALUE_LENGTH]; reported under `maxValueLength`.
     *
     * @since 1.0.0
     */
    public val VALUE_LENGTH_OUT_OF_RANGE: ViolationCode =
        ViolationCode("katalog.web.value-length-out-of-range")

    /**
     * The most keys are not between 1 and [WebLimits.HARD_MAX_KEYS]; reported under `maxKeys`.
     *
     * @since 1.0.0
     */
    public val KEY_COUNT_OUT_OF_RANGE: ViolationCode = ViolationCode("katalog.web.key-count-out-of-range")

    /**
     * The root of an [OpfsProvider] is deeper than [WebLimits.MAX_DEPTH] or holds a name the origin private file
     * system refuses or `ReservedNames` reserves; reported under `root`.
     *
     * @since 1.0.0
     */
    public val INVALID_ROOT: ViolationCode = ViolationCode("katalog.web.invalid-root")

    /**
     * The namespace of an [OpfsProvider] breaks the grammar of a prefix; reported under `namespace`.
     *
     * @since 1.0.0
     */
    public val INVALID_NAMESPACE: ViolationCode = ViolationCode("katalog.web.invalid-namespace")
}
