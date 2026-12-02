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

package com.davils.katalog.testing.archive

import kotlinx.io.bytestring.ByteString

/**
 * Writes the ZIP archive [block] declares, byte by byte and without a compression library, on every target.
 *
 * ```kotlin
 * val slip = zipArchive { file("../../etc/passwd", "root") }
 * val bomb = zipArchive {
 *     entry("zeros") {
 *         data = ByteString(ByteArray(10_000_000))
 *         deflated()
 *     }
 * }
 * ```
 *
 * @param block the declaration of the archive.
 * @return the bytes of the archive.
 * @since 1.0.0
 */
public fun zipArchive(block: ZipArchiveBuilder.() -> Unit): ByteString {
    val builder = ZipArchiveBuilder()
    builder.block()
    return builder.build()
}
