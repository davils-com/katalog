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

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.katalog.directories.HostPath
import com.davils.katalog.directories.PathStyle
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * The declaration of a [LocalProviderBuilder], validated before the provider is created.
 *
 * @param builder the builder whose declaration this is.
 * @since 1.0.0
 */
public class LocalProviderConfiguration internal constructor(builder: LocalProviderBuilder) : Validatable {
    /**
     * See [LocalProviderBuilder.root].
     *
     * @since 1.0.0
     */
    public val root: HostPath? = builder.root

    /**
     * See [LocalProviderBuilder.symbolicLinks].
     *
     * @since 1.0.0
     */
    public val symbolicLinks: SymbolicLinkPolicy = builder.symbolicLinks

    /**
     * See [LocalProviderBuilder.durability].
     *
     * @since 1.0.0
     */
    public val durability: Durability = builder.durability

    /**
     * See [LocalProviderBuilder.watcher].
     *
     * @since 1.0.0
     */
    public val watcher: WatcherPreference = builder.watcher

    /**
     * See [LocalProviderBuilder.isOwnerOnly].
     *
     * @since 1.0.0
     */
    public val isOwnerOnly: Boolean = builder.isOwnerOnly

    /**
     * See [LocalProviderBuilder.isRootCreated].
     *
     * @since 1.0.0
     */
    public val isRootCreated: Boolean = builder.isRootCreated

    /**
     * See [LocalProviderBuilder.stagingGrace].
     *
     * @since 1.0.0
     */
    public val stagingGrace: Duration = builder.stagingGrace

    /**
     * See [LocalProviderBuilder.clock].
     *
     * @since 1.0.0
     */
    public val clock: Clock = builder.clock

    /**
     * See [LocalProviderBuilder.context].
     *
     * @since 1.0.0
     */
    public val context: CoroutineContext = builder.context

    /**
     * See [LocalProviderBuilder.logging].
     *
     * @since 1.2.0
     */
    public val logging: FileSystemLogging = builder.logging

    internal val style: PathStyle = builder.style

    private val facts: List<Any?>
        get() = listOf(
            root,
            symbolicLinks,
            durability,
            watcher,
            isOwnerOnly,
            isRootCreated,
            stagingGrace,
            clock,
            context,
            logging,
        )

    override fun ValidationScope.validate() {
        val declared = root
        if (declared == null) fail(::root, "must be declared", LocalViolationCodes.MISSING_ROOT)
        if (declared != null && declared.style != style) {
            fail(::root, "is written in another style than $style", LocalViolationCodes.STYLE_MISMATCH)
        }
        val ceiling = LocalLimits.MAX_STAGING_GRACE_HOURS.hours
        if (stagingGrace.isNegative() || stagingGrace > ceiling) {
            fail(::stagingGrace, "must lie between zero and $ceiling", LocalViolationCodes.INVALID_DURATION)
        }
    }

    override fun equals(other: Any?): Boolean = other is LocalProviderConfiguration && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    /**
     * Returns the configuration without the root, which may name the user.
     *
     * @return the configuration as text.
     * @since 1.0.0
     */
    override fun toString(): String = "LocalProviderConfiguration(symbolicLinks=$symbolicLinks, " +
        "durability=$durability, watcher=$watcher, isOwnerOnly=$isOwnerOnly, isRootCreated=$isRootCreated, " +
        "stagingGrace=$stagingGrace, logging=$logging)"
}
