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

package com.davils.katalog.archive.fixture

import com.davils.katalog.archive.internal.ArchiveException
import com.davils.katalog.archive.internal.ArchiveProblem
import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.zip.RangedSource
import com.davils.katalog.archive.internal.zip.ZipArchive
import com.davils.katalog.archive.internal.zip.ZipEntry
import com.davils.katalog.testing.archive.ZipArchiveBuilder
import com.davils.katalog.testing.archive.zipArchive
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.ByteStringBuilder

internal fun sourceOf(bytes: ByteArray): RangedSource = RangedSource { offset, length ->
    ByteString(bytes, startIndex = offset.toInt(), endIndex = offset.toInt() + length)
}

internal suspend fun open(bytes: ByteArray, limits: ReadLimits = TestLimits.DEFAULT): ZipArchive =
    ZipArchive.open(reader = sourceOf(bytes), size = bytes.size.toLong(), limits = limits)

internal suspend fun open(bytes: ByteArray, limits: TestLimits.() -> Unit): ZipArchive {
    val declared = TestLimits()
    declared.limits()
    return open(bytes, declared.build())
}

internal fun zip(block: ZipArchiveBuilder.() -> Unit): ByteArray = zipArchive(block).toByteArray()

internal inline fun problemOf(block: () -> Any?): ArchiveProblem = shouldThrow<ArchiveException> { block() }.problem

internal fun corruption(defect: Defect): ArchiveProblem = ArchiveProblem.Corrupt(defect)

internal fun ZipArchive.entry(name: String): ZipEntry = index.entries.first { entry -> entry.name == name }

internal suspend fun ZipArchive.bytes(entry: ZipEntry): ByteArray {
    val stream = stream(entry)
    val collected = ByteStringBuilder()
    do {
        val chunk = stream.read()
        chunk?.let { bytes -> collected.append(bytes.toByteArray()) }
    } while (chunk != null)
    return collected.toByteString().toByteArray()
}

internal suspend fun ZipArchive.text(name: String): String = bytes(entry(name)).decodeToString()

internal fun ZipArchive.names(): List<String> = index.entries.map(ZipEntry::name)
