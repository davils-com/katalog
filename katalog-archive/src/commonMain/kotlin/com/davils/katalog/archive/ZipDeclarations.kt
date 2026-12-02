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

package com.davils.katalog.archive

/**
 * Declares the limits only a ZIP archive has.
 *
 * ```kotlin
 * val limits = zipLimits {
 *     maxEntrySize = 256.mebibytes
 *     maxInMemorySize = 16.mebibytes
 * }
 * ```
 *
 * @param block the declaration.
 * @return the validated limits.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit is not positive, lies above its hard
 * ceiling or contradicts another limit; every violation carries one of [ArchiveViolationCodes].
 * @since 1.0.0
 */
public fun zipLimits(block: ZipLimitsBuilder.() -> Unit): ZipLimits {
    val builder = ZipLimitsBuilder()
    builder.block()
    return builder.build()
}

/**
 * Creates the opener of ZIP and JAR archives, to be registered with a file system.
 *
 * ```kotlin
 * val files = fileSystem(scope) {
 *     mount(Scheme.of("app")) { memory(memoryProvider()) }
 *     opener(zipOpener())
 * }
 * val manifest = files.readText(Path.parse("app://lib/tool.jar!/META-INF/MANIFEST.MF"))
 * ```
 *
 * @param limits the limits only a ZIP archive has; [ZipLimits.DEFAULT] by default.
 * @return the opener.
 * @since 1.0.0
 */
public fun zipOpener(limits: ZipLimits = ZipLimits.DEFAULT): ZipOpener = ZipOpener(limits)
