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

package com.davils.katalog.web

import com.davils.katalog.web.internal.StorageKeys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * The declaration of a [WebStorageBuilder], validated before the storage is created.
 *
 * @property area the Web Storage area the storage reads and writes.
 * @property prefix see [WebStorageBuilder.prefix].
 * @property maxValueLength see [WebStorageBuilder.maxValueLength].
 * @property maxKeys see [WebStorageBuilder.maxKeys].
 * @since 1.0.0
 */
public class WebStorageConfiguration internal constructor(
    public val area: WebStorageArea,
    public val prefix: String,
    public val maxValueLength: Int,
    public val maxKeys: Int,
) : Validatable {
    private val facts: List<Any> get() = listOf(area, prefix, maxValueLength, maxKeys)

    override fun ValidationScope.validate() {
        if (!StorageKeys.isValidPrefix(prefix)) {
            fail(::prefix, "is no prefix of ASCII letters, digits and '.-_$:'", WebViolationCodes.INVALID_PREFIX)
        }
        if (maxValueLength !in 1..WebLimits.HARD_MAX_VALUE_LENGTH) {
            fail(
                ::maxValueLength,
                "is not between 1 and ${WebLimits.HARD_MAX_VALUE_LENGTH}",
                WebViolationCodes.VALUE_LENGTH_OUT_OF_RANGE,
            )
        }
        if (maxKeys !in 1..WebLimits.HARD_MAX_KEYS) {
            fail(::maxKeys, "is not between 1 and ${WebLimits.HARD_MAX_KEYS}", WebViolationCodes.KEY_COUNT_OUT_OF_RANGE)
        }
    }

    override fun equals(other: Any?): Boolean = other is WebStorageConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String =
        "WebStorageConfiguration(area=$area, prefix=${SafeText.quoted(prefix)}, maxValueLength=$maxValueLength, " +
            "maxKeys=$maxKeys)"
}
