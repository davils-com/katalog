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

package com.davils.katalog.core.append

import com.davils.katalog.core.internal.inLimit
import com.davils.katalog.core.internal.inSetting
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * How an [Appender] starts a new file once its file is full.
 *
 * Before an append would make the file larger than [maxSize], the appender renames `inventory.log` to
 * `inventory.1.log`, shifts the older files one number up, deletes the one past [keep] and appends to a new, empty
 * `inventory.log`. A name without an extension gets the number at its end, `inventory` becomes `inventory.1`. An
 * append that is larger than [maxSize] on its own goes into a new file of its own, up to the most bytes a file of the
 * mount may have.
 *
 * @property maxSize the size a file may reach before the next append rotates it; at most
 * [FileSystemLimits.HARD_MAX_FILE_SIZE].
 * @property keep how many rotated files are kept; at most [FileSystemLimits.MAX_ROTATED_FILES].
 * @since 1.1.0
 */
public class Rotation internal constructor(public val maxSize: Long, public val keep: Int) : Validatable {
    private val facts: List<Any> get() = listOf(maxSize, keep)

    override fun ValidationScope.validate() {
        inLimit(property = ::maxSize, value = maxSize, ceiling = FileSystemLimits.HARD_MAX_FILE_SIZE)
        inSetting(property = ::keep, value = keep, ceiling = FileSystemLimits.MAX_ROTATED_FILES)
    }

    override fun equals(other: Any?): Boolean = other is Rotation && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "Rotation(maxSize=$maxSize, keep=$keep)"

    /**
     * Holds the default rotation.
     *
     * @since 1.1.0
     */
    public companion object {
        /**
         * The rotation of a [RotationBuilder] that changes nothing.
         *
         * @since 1.1.0
         */
        public val DEFAULT: Rotation = RotationBuilder().build()
    }
}
