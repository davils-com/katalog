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

package com.davils.katalog.core.ignore

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares the [IgnoreRules] of a file system or of a mount.
 *
 * A builder is used once and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class IgnoreRulesBuilder internal constructor() : ValidatingBuilder<IgnoreRules>() {
    private val names: MutableList<String> = mutableListOf()
    private val patterns: MutableList<String> = mutableListOf()

    /**
     * Ignores every entry with one of [names], such as `.git` or `node_modules`, and everything below it.
     *
     * @param names single names of a path.
     * @since 1.0.0
     */
    public fun name(vararg names: String) {
        checkOpen()
        this.names += names
    }

    /**
     * Ignores every path one of [patterns] matches, and everything below it.
     *
     * @param patterns globs over the names below the root of a mount.
     * @since 1.0.0
     */
    public fun glob(vararg patterns: String) {
        checkOpen()
        this.patterns += patterns
    }

    override fun assemble(): IgnoreRules = IgnoreRules(names, patterns)
}
