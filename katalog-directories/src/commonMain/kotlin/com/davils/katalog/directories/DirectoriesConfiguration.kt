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

package com.davils.katalog.directories

import com.davils.katalog.files.PathStyle
import com.davils.knot.environment.Environment
import com.davils.knot.platform.Host
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableMap
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.naming.NameRule
import com.davils.kore.core.naming.nameRule
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * The declaration of a [DirectoriesBuilder], validated before any directory is resolved.
 *
 * @property application see [DirectoriesBuilder.application].
 * @property qualifier see [DirectoriesBuilder.qualifier].
 * @property portableRoot see [DirectoriesBuilder.portableRoot].
 * @property environment see [DirectoriesBuilder.environment].
 * @property host see [DirectoriesBuilder.host].
 * @property home see [DirectoriesBuilder.home].
 * @property temporaryDirectory see [DirectoriesBuilder.temporaryDirectory].
 * @since 1.0.0
 */
public class DirectoriesConfiguration internal constructor(
    public val application: String,
    public val qualifier: String?,
    public val portableRoot: HostPath?,
    public val environment: Environment,
    public val host: Host,
    public val home: String?,
    public val temporaryDirectory: String?,
    overrides: Map<StorageArea, HostPath>,
    duplicates: Set<StorageArea>,
) : Validatable {
    /**
     * The areas placed by [DirectoriesBuilder.override].
     *
     * @since 1.0.0
     */
    public val overrides: Map<StorageArea, HostPath> = overrides.immutableMap()
    private val duplicates: Set<StorageArea> = duplicates.immutableSet()

    /**
     * The style of every path of the resolved directories, derived from [host].
     *
     * @since 1.0.0
     */
    public val style: PathStyle get() = PathStyle.of(host.system)

    private val facts: List<Any?>
        get() = listOf(application, qualifier, portableRoot, environment, host, home, temporaryDirectory, overrides)

    override fun ValidationScope.validate() {
        if (!isValidName(application)) {
            fail(::application, "is no lower-case kebab name", DirectoriesViolationCodes.INVALID_APPLICATION)
        }
        val declaredQualifier = qualifier
        if (declaredQualifier != null && !isValidName(declaredQualifier)) {
            fail(::qualifier, "is no lower-case kebab name", DirectoriesViolationCodes.INVALID_QUALIFIER)
        }
        if (portableRoot != null && portableRoot.style != style) {
            fail(::portableRoot, "is written in another style than $style", DirectoriesViolationCodes.STYLE_MISMATCH)
        }
        validateOverrides()
    }

    private fun ValidationScope.validateOverrides() {
        val declared = overrides.mapKeys { [area, _] -> area.identifier }
        each(::overrides, declared) { path ->
            if (path.style != style) {
                fail(
                    "is written in another style than $style",
                    DirectoriesViolationCodes.STYLE_MISMATCH,
                )
            }
        }
        val repeated = duplicates.associateBy { area -> area.identifier }
        each(::overrides, repeated) { fail("is overridden twice", DirectoriesViolationCodes.DUPLICATE_OVERRIDE) }
    }

    private fun isValidName(name: String): Boolean =
        applicationRule.matches(name) && HostPath.problemOfName(name, PathStyle.Windows) == null

    override fun equals(other: Any?): Boolean = other is DirectoriesConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String =
        "DirectoriesConfiguration(application=$application, qualifier=${qualifier ?: NONE}, system=${host.system}, " +
            "overrides=${overrides.keys.sorted()})"

    private companion object {
        private const val NONE: String = "none"

        private val applicationRule: NameRule = nameRule {
            maxLength = DirectoriesLimits.MAX_APPLICATION_LENGTH
            example = "inventory"
        }
    }
}
