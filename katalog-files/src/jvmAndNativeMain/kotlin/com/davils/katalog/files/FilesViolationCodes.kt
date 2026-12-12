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

package com.davils.katalog.files

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes of the violations a [LocalFilesConfiguration] reports.
 *
 * The values never change once released.
 *
 * @since 2.0.0
 */
public object FilesViolationCodes {
    /**
     * A limit is zero, negative or beyond its bound in [FilesLimits].
     *
     * @since 2.0.0
     */
    public val LIMIT_OUT_OF_RANGE: ViolationCode = ViolationCode("katalog.files.limit-out-of-range")

    /**
     * The timeout of a lock or its poll interval is not positive, or the interval is longer than the timeout.
     *
     * @since 2.0.0
     */
    public val INVALID_LOCK_TIMING: ViolationCode = ViolationCode("katalog.files.invalid-lock-timing")
}
