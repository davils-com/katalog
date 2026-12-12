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

package com.davils.katalog.directories

import com.davils.katalog.files.PathStyle
import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes that the validation of a [DirectoriesBuilder] reports.
 *
 * Every code is a stable name in the `katalog.directories` namespace. No violation shows a path, because a
 * path may come from an environment variable.
 *
 * @since 1.0.0
 */
public object DirectoriesViolationCodes {
    /**
     * The application is no lower-case kebab name such as `inventory` of at most
     * [DirectoriesLimits.MAX_APPLICATION_LENGTH] characters, or is reserved by Windows; reported under `application`.
     *
     * @since 1.0.0
     */
    public val INVALID_APPLICATION: ViolationCode = ViolationCode("katalog.directories.invalid-application")

    /**
     * The qualifier breaks the rules of the application name; reported under `qualifier`.
     *
     * @since 1.0.0
     */
    public val INVALID_QUALIFIER: ViolationCode = ViolationCode("katalog.directories.invalid-qualifier")

    /**
     * A portable root or an override is written in another [PathStyle] than the system the directories are resolved
     * for; reported under `portableRoot` or `overrides["<area>"]`.
     *
     * @since 1.0.0
     */
    public val STYLE_MISMATCH: ViolationCode = ViolationCode("katalog.directories.style-mismatch")

    /**
     * An area was overridden twice; reported under `overrides["<area>"]`.
     *
     * @since 1.0.0
     */
    public val DUPLICATE_OVERRIDE: ViolationCode = ViolationCode("katalog.directories.duplicate-override")
}
