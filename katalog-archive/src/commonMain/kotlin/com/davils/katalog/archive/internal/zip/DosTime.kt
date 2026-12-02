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

package com.davils.katalog.archive.internal.zip

private const val YEAR_SHIFT: Int = 9
private const val MONTH_SHIFT: Int = 5
private const val MONTH_MASK: Int = 0xF
private const val DAY_MASK: Int = 0x1F
private const val HOUR_SHIFT: Int = 11
private const val MINUTE_SHIFT: Int = 5
private const val MINUTE_MASK: Int = 0x3F
private const val SECOND_MASK: Int = 0x1F
private const val FIRST_YEAR: Int = 1980
private const val MONTHS: Int = 12
private const val LAST_DAY: Int = 31
private const val MARCH_SHIFT: Int = 9
private const val MONTHS_BEFORE_MARCH: Int = 14
private const val ERA_YEARS: Int = 400
private const val ERA_DAYS: Long = 146_097L
private const val YEAR_DAYS: Int = 365
private const val LEAP_EVERY: Int = 4
private const val CENTURY: Int = 100
private const val MONTH_DAYS_FACTOR: Int = 153
private const val MONTH_DAYS_DIVISOR: Int = 5
private const val EPOCH_OFFSET_DAYS: Long = 719_468L
private const val SECONDS_PER_DAY: Long = 86_400L
private const val SECONDS_PER_HOUR: Int = 3_600
private const val SECONDS_PER_MINUTE: Int = 60

internal fun dosEpochSeconds(time: Int, date: Int): Long {
    val year = FIRST_YEAR + (date ushr YEAR_SHIFT)
    val month = (date ushr MONTH_SHIFT and MONTH_MASK).coerceIn(minimumValue = 1, maximumValue = MONTHS)
    val day = (date and DAY_MASK).coerceIn(minimumValue = 1, maximumValue = LAST_DAY)
    val seconds = (time ushr HOUR_SHIFT) *
        SECONDS_PER_HOUR +
        (time ushr MINUTE_SHIFT and MINUTE_MASK) *
        SECONDS_PER_MINUTE +
        (time and SECOND_MASK) *
        2
    return daysFromCivil(year = year, month = month, day = day) * SECONDS_PER_DAY + seconds
}

private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val shiftedYear = year - (MONTHS_BEFORE_MARCH - month) / MONTHS
    val era = shiftedYear / ERA_YEARS
    val yearOfEra = shiftedYear - era * ERA_YEARS
    val dayOfYear = (MONTH_DAYS_FACTOR * ((month + MARCH_SHIFT) % MONTHS) + 2) / MONTH_DAYS_DIVISOR + day - 1
    val dayOfEra = yearOfEra * YEAR_DAYS + yearOfEra / LEAP_EVERY - yearOfEra / CENTURY + dayOfYear
    return era * ERA_DAYS + dayOfEra - EPOCH_OFFSET_DAYS
}
