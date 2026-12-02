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

package com.davils.katalog.core.memory

import com.davils.katalog.core.file.FileOwner
import com.davils.katalog.core.internal.inLimit
import com.davils.katalog.core.internal.inSetting
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.time.Clock

/**
 * The declaration of a [MemoryProviderBuilder].
 *
 * @property clock see [MemoryProviderBuilder.clock].
 * @property owner see [MemoryProviderBuilder.owner].
 * @property maxFileSize see [MemoryProviderBuilder.maxFileSize], at most [FileSystemLimits.HARD_MAX_FILE_SIZE].
 * @property maxTotalBytes see [MemoryProviderBuilder.maxTotalBytes], at most
 * [FileSystemLimits.HARD_MAX_OPERATION_BYTES].
 * @property maxNodes see [MemoryProviderBuilder.maxNodes], at most [FileSystemLimits.HARD_SNAPSHOT_NODES].
 * @property hintCapacity see [MemoryProviderBuilder.hintCapacity], at most [FileSystemLimits.HARD_HINT_CAPACITY].
 * @since 1.0.0
 */
public class MemoryProviderConfiguration internal constructor(
    public val clock: Clock,
    public val owner: FileOwner,
    public val maxFileSize: Long,
    public val maxTotalBytes: Long,
    public val maxNodes: Int,
    public val hintCapacity: Int,
) : Validatable {
    override fun ValidationScope.validate() {
        inLimit(property = ::maxFileSize, value = maxFileSize, ceiling = FileSystemLimits.HARD_MAX_FILE_SIZE)
        inLimit(property = ::maxTotalBytes, value = maxTotalBytes, ceiling = FileSystemLimits.HARD_MAX_OPERATION_BYTES)
        inSetting(property = ::maxNodes, value = maxNodes, ceiling = FileSystemLimits.HARD_SNAPSHOT_NODES)
        inSetting(property = ::hintCapacity, value = hintCapacity, ceiling = FileSystemLimits.HARD_HINT_CAPACITY)
    }

    override fun toString(): String = "MemoryProviderConfiguration(maxFileSize=$maxFileSize, " +
        "maxTotalBytes=$maxTotalBytes, maxNodes=$maxNodes, hintCapacity=$hintCapacity)"
}
