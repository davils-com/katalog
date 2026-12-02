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

package com.davils.katalog.web

import com.davils.katalog.web.internal.StorageBackend
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares the prefix and the limits of a [WebStorage].
 *
 * A builder is used once, inside [webStorage], and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class WebStorageBuilder internal constructor(private val area: WebStorageArea) :
    ValidatingBuilder<WebStorageConfiguration>() {
    internal var backend: StorageBackend? = null

    /**
     * The prefix of every key of the storage, such as `inventory.`; required. It is 1 to [WebLimits.MAX_PREFIX_LENGTH]
     * characters of the grammar of keys and starts with an ASCII letter or digit. The storage sees, counts and clears
     * only the entries whose key starts with it, so two applications of one origin stay apart by their prefixes.
     *
     * @since 1.0.0
     */
    public var prefix: String = ""

    /**
     * The longest value the storage writes or returns, in UTF-16 code units, from 1 to
     * [WebLimits.HARD_MAX_VALUE_LENGTH]; [WebLimits.MAX_VALUE_LENGTH] by default.
     *
     * @since 1.0.0
     */
    public var maxValueLength: Int = WebLimits.MAX_VALUE_LENGTH

    /**
     * The most keys the storage holds under its prefix, from 1 to [WebLimits.HARD_MAX_KEYS]; [WebLimits.MAX_KEYS] by
     * default. A write of a new key beyond it is refused.
     *
     * @since 1.0.0
     */
    public var maxKeys: Int = WebLimits.MAX_KEYS

    override fun assemble(): WebStorageConfiguration = WebStorageConfiguration(
        area = area,
        prefix = prefix,
        maxValueLength = maxValueLength,
        maxKeys = maxKeys,
    )
}
