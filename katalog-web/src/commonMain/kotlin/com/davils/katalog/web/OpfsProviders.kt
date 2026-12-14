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

import com.davils.katalog.core.mount.MountBuilder
import com.davils.katalog.web.internal.OpfsSeams

/**
 * Creates a provider over the origin private file system of the browser.
 *
 * ```kotlin
 * val provider = opfsProvider { root = RelativePath.parse("inventory") }
 * ```
 *
 * Creating never touches the storage and never fails because of the runtime: where there is no origin private file
 * system, such as on the JVM or on Kotlin/Native, every call of the provider returns `FileFailure.Unavailable`.
 *
 * @param block declares the root, the namespace and the change hints.
 * @return the provider.
 * @throws com.davils.kore.core.validation.report.ValidationException if a declaration breaks a rule, with the codes
 * of [WebViolationCodes].
 * @since 1.0.0
 */
public fun opfsProvider(block: OpfsProviderBuilder.() -> Unit = {}): OpfsProvider {
    val builder = OpfsProviderBuilder()
    builder.block()
    val seams = builder.seams ?: OpfsSeams()
    return OpfsProvider(configuration = builder.build(), seams = seams)
}

/**
 * Mounts [provider], a provider over the origin private file system, as the provider of this mount.
 *
 * @param provider the provider; a new one over the whole origin private file system by default.
 * @since 1.0.0
 */
public fun MountBuilder.opfs(provider: OpfsProvider = opfsProvider()) {
    this.provider = provider
}
