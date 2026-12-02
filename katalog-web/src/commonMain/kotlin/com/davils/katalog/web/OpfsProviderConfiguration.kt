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

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ReservedNames
import com.davils.katalog.web.internal.OpfsNames
import com.davils.katalog.web.internal.StorageKeys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * The declaration of an [OpfsProviderBuilder], validated before the provider is created.
 *
 * @property root see [OpfsProviderBuilder.root].
 * @property namespace see [OpfsProviderBuilder.namespace].
 * @property isBroadcasting see [OpfsProviderBuilder.isBroadcasting].
 * @property isObserving see [OpfsProviderBuilder.isObserving].
 * @since 1.0.0
 */
public class OpfsProviderConfiguration internal constructor(
    public val root: RelativePath,
    public val namespace: String,
    public val isBroadcasting: Boolean,
    public val isObserving: Boolean,
) : Validatable {
    private val facts: List<Any> get() = listOf(root, namespace, isBroadcasting, isObserving)

    override fun ValidationScope.validate() {
        val isRootValid = root.depth <= WebLimits.MAX_DEPTH &&
            root.segments.all { name -> OpfsNames.isValid(name) && !ReservedNames.isReserved(name) }
        if (!isRootValid) {
            fail(::root, "is no path of valid, unreserved names", WebViolationCodes.INVALID_ROOT)
        }
        if (!StorageKeys.isValidPrefix(namespace)) {
            fail(::namespace, "is no prefix of ASCII letters, digits and '.-_$:'", WebViolationCodes.INVALID_NAMESPACE)
        }
    }

    override fun equals(other: Any?): Boolean = other is OpfsProviderConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "OpfsProviderConfiguration(root=${SafeText.quoted(root.toString())}, " +
        "namespace=${SafeText.quoted(namespace)}, isBroadcasting=$isBroadcasting, isObserving=$isObserving)"
}
