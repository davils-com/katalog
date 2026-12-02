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

package com.davils.katalog.archive.internal.zip

import com.davils.katalog.archive.SkippedEntry
import com.davils.katalog.archive.UnsafeEntryReason
import com.davils.katalog.archive.ZipLimits
import com.davils.katalog.archive.internal.ArchiveLimit
import com.davils.katalog.archive.internal.ReadLimits
import com.davils.katalog.archive.internal.UnsupportedFeature
import com.davils.katalog.archive.internal.checkLimit
import com.davils.katalog.archive.internal.name.EntryRules
import com.davils.katalog.archive.internal.name.NameTree

internal class IndexBuilder(private val limits: ReadLimits) {
    private val rules: EntryRules = EntryRules(limits)
    private val tree: NameTree = NameTree()
    private val entries: MutableList<ZipEntry> = mutableListOf()
    private val skipped: MutableList<SkippedEntry> = mutableListOf()
    private var declared: Long = 0L

    fun offer(record: CentralRecord, dataOffset: Long) {
        val decoded = record.decodedName()
        val entry = entryOf(record = record, name = decoded.text, dataOffset = dataOffset)
        val reason = UnsafeEntryReason.InvalidEncoding.takeUnless { decoded.isValid }
            ?: rules.reasonFor(decoded.text)
            ?: tree.offer(entry)
        reason?.let { found ->
            skipped += SkippedEntry(
                position = record.position,
                name = decoded.text,
                reason = found,
            )
        }
        if (reason == null) admit(entry)
    }

    fun build(sourceSize: Long, prepended: Long): ZipIndex {
        if (declared > ZipLimits.MIN_RATIO_CHECKED_SIZE) {
            checkLimit(
                ArchiveLimit.CompressionRatio,
                actual = declared / sourceSize,
                allowed = limits.maxCompressionRatio.toLong(),
            )
        }
        return ZipIndex(
            entries = entries.toList(),
            skipped = skipped.toList(),
            tree = tree,
            prepended = prepended,
            declaredSize = declared,
        )
    }

    private fun admit(entry: ZipEntry) {
        entries += entry
        val allowed = limits.maxTotalDeclaredSize
        val counted = minOf(a = entry.size, b = allowed + 1L).takeUnless { entry.isDirectory }
        val total = declared + counted.orZero()
        checkLimit(ArchiveLimit.TotalDeclaredSize, actual = total, allowed = allowed)
        declared = total
    }

    private fun Long?.orZero(): Long = this ?: 0L

    private fun entryOf(record: CentralRecord, name: String, dataOffset: Long): ZipEntry {
        val isEncrypted = record.flags and ZipFormat.ENCRYPTION_FLAGS != 0
        val isKnownMethod = record.method == ZipFormat.STORED || record.method == ZipFormat.DEFLATED
        val unsupported = UnsupportedFeature.Encryption.takeIf { isEncrypted }
            ?: UnsupportedFeature.CompressionMethod.takeUnless { isKnownMethod }
        return ZipEntry(
            position = record.position,
            name = name,
            isDirectory = name.endsWith(ZipFormat.DIRECTORY_SUFFIX),
            method = record.method,
            crc = record.crc,
            compressedSize = record.compressedSize,
            size = record.size,
            dataOffset = dataOffset,
            modifiedEpochSeconds = record.modifiedEpochSeconds,
            unsupported = unsupported,
        )
    }
}
