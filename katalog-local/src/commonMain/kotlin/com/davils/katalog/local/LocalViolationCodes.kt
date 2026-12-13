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

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes that the validation of a [LocalProviderBuilder] reports.
 *
 * Every code is a stable name in the `katalog.local` namespace. No violation shows a path.
 *
 * @since 1.0.0
 */
public object LocalViolationCodes {
    /**
     * No root was declared; reported under `root`.
     *
     * @since 1.0.0
     */
    public val MISSING_ROOT: ViolationCode = ViolationCode("katalog.local.missing-root")

    /**
     * The root is written in another `PathStyle` than the operating system the program runs on; reported under
     * `root`.
     *
     * @since 1.0.0
     */
    public val STYLE_MISMATCH: ViolationCode = ViolationCode("katalog.local.style-mismatch")

    /**
     * A duration is negative or longer than its ceiling in [LocalLimits]; reported under its property.
     *
     * @since 1.0.0
     */
    public val INVALID_DURATION: ViolationCode = ViolationCode("katalog.local.invalid-duration")
}
