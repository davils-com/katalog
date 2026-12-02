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

package com.davils.katalog.core.internal

import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.reflect.KProperty
import kotlin.time.Duration

internal fun ValidationScope.inLimit(property: KProperty<*>, value: Long, ceiling: Long) {
    inRange(property = property, value = value, ceiling = ceiling, code = FileSystemViolationCodes.INVALID_LIMIT)
}

internal fun ValidationScope.inSetting(property: KProperty<*>, value: Int, ceiling: Int) {
    inRange(
        property = property,
        value = value.toLong(),
        ceiling = ceiling.toLong(),
        code = FileSystemViolationCodes.INVALID_SETTING,
    )
}

internal fun ValidationScope.inDuration(property: KProperty<*>, value: Duration) {
    if (value.isPositive() && value <= FileSystemLimits.HARD_TIMEOUT) return
    fail(
        property,
        "must be positive and at most ${FileSystemLimits.HARD_TIMEOUT}, but was $value",
        FileSystemViolationCodes.INVALID_DURATION,
    )
}

private fun ValidationScope.inRange(property: KProperty<*>, value: Long, ceiling: Long, code: ViolationCode) {
    if (value in 1L..ceiling) return
    fail(property, "must lie between 1 and $ceiling, but was $value", code)
}
