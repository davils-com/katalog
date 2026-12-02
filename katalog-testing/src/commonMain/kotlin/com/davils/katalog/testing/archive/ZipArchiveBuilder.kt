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

import com.davils.kore.core.annotation.DavilsDsl
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.ByteStringBuilder
import kotlinx.io.bytestring.encodeToByteString

private const val END_SIGNATURE: Int = 0x06054b50
private const val ZIP64_END_SIGNATURE: Int = 0x06064b50
private const val ZIP64_LOCATOR_SIGNATURE: Int = 0x07064b50
private const val DESCRIPTOR_SIGNATURE: Int = 0x08074b50
private const val VERSION: Int = 20
private const val ZIP64_VERSION: Int = 45
private const val MAX_U16: Int = 0xFFFF
private const val MAX_U32: Long = 0xFFFF_FFFFL
private const val ZIP64_RECORD_SIZE: Long = 44L
private const val ZIP64_EXTRA_ID: Int = 1
private const val LONG_SIZE: Int = 8
private const val CENTRAL_ZIP64_FIELDS: Int = 3
private const val BYTE_MASK: Long = 0xFFL

/**
 * Declares a ZIP archive for a test, written by [zipArchive]: valid by default, and every field of its end records
 * open to a lie, such as prepended data, a comment length that does not reach the end, a central directory that
 * declares more entries than it holds or a Zip64 record that is nowhere to be found.
 *
 * Together with [ZipEntryBuilder] it writes the malicious archives a reader must survive, such as zip slips, zip
 * bombs, overlapping entries and lying sizes. A builder is used once and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ZipArchiveBuilder internal constructor() {
    private val entries: MutableList<ZipEntryBuilder> = mutableListOf()

    /**
     * The bytes in front of the archive, such as the program of a self-extracting archive; every offset of the archive
     * stays relative to its own start, so the offsets shift by them.
     *
     * @since 1.0.0
     */
    public var prefix: ByteString = ByteString()

    /**
     * The comment of the archive behind its end of central directory record.
     *
     * @since 1.0.0
     */
    public var comment: ByteString = ByteString()

    /**
     * The bytes behind the comment, which the declared length of the comment does not cover.
     *
     * @since 1.0.0
     */
    public var trailing: ByteString = ByteString()

    /**
     * The bytes behind the last record of the central directory, counted in its size.
     *
     * @since 1.0.0
     */
    public var centralPadding: ByteString = ByteString()

    /**
     * Whether the archive ends with a Zip64 end of central directory record and its locator, with `0xFFFF` and
     * `0xFFFFFFFF` in the fields of the classic record.
     *
     * @since 1.0.0
     */
    public var isZip64End: Boolean = false

    /**
     * The extensible data of the Zip64 record.
     *
     * @since 1.0.0
     */
    public var zip64Extensible: ByteString = ByteString()

    /**
     * The offset of the Zip64 record in its locator in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var zip64RecordOffset: Long? = null

    /**
     * The size of the Zip64 record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var zip64RecordSize: Long? = null

    /**
     * The number of the disk of the Zip64 record.
     *
     * @since 1.0.0
     */
    public var zip64Disk: Long = 0L

    /**
     * The number of entries in the Zip64 record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var zip64Entries: Long? = null

    /**
     * The offset of the central directory in the Zip64 record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var zip64CentralOffset: Long? = null

    /**
     * The disk of the Zip64 record named in its locator.
     *
     * @since 1.0.0
     */
    public var locatorDisk: Int = 0

    /**
     * The number of disks named in the locator of the Zip64 record.
     *
     * @since 1.0.0
     */
    public var locatorDisks: Int = 1

    /**
     * The number of the disk of the end of central directory record.
     *
     * @since 1.0.0
     */
    public var endDisk: Int = 0

    /**
     * The number of entries in the end of central directory record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var endEntries: Int? = null

    /**
     * The number of entries on this disk in the end of central directory record, or `null` for [endEntries].
     *
     * @since 1.0.0
     */
    public var endEntriesOnDisk: Int? = null

    /**
     * The size of the central directory in the end record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var endCentralSize: Long? = null

    /**
     * The offset of the central directory in the end record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var endCentralOffset: Long? = null

    /**
     * The length of the comment in the end record in place of the real one, or `null`.
     *
     * @since 1.0.0
     */
    public var endCommentLength: Int? = null

    /**
     * Adds an entry named [name].
     *
     * @param name the name, encoded as UTF-8 unless the block sets [ZipEntryBuilder.rawName].
     * @param block the declaration of the entry.
     * @since 1.0.0
     */
    public fun entry(name: String, block: ZipEntryBuilder.() -> Unit = {}) {
        entries += ZipEntryBuilder(name).apply(block)
    }

    /**
     * Adds a stored file named [name] holding [text] as UTF-8.
     *
     * @param name the name of the file.
     * @param text the content.
     * @since 1.0.0
     */
    public fun file(name: String, text: String) {
        entry(name) { data = text.encodeToByteString() }
    }

    internal fun build(): ByteString {
        val out = ByteStringBuilder()
        val offsets = entries.map { entry -> out.size.toLong().also { local(out, entry) } }
        val centralStart = out.size.toLong()
        entries.zip(offsets).forEach { (entry, offset) -> central(out, entry, offset) }
        out.append(centralPadding.toByteArray())
        val centralSize = out.size - centralStart
        if (isZip64End) zip64End(out, centralStart = centralStart, centralSize = centralSize)
        end(out, centralStart = centralStart, centralSize = centralSize)
        out.append(trailing.toByteArray())
        val archive = out.toByteString()
        return ByteString(prefix.toByteArray() + archive.toByteArray())
    }

    private fun local(out: ByteStringBuilder, entry: ZipEntryBuilder) {
        val compressed = entry.compressed
        val name = entry.localName ?: entry.rawName
        val zip64 = zip64Local(entry, compressed).takeIf { entry.isZip64 } ?: ByteArray(0)
        val extra = zip64 + entry.localExtra.toByteArray()
        out.int(entry.localSignature)
        out.short(VERSION)
        out.short(entry.localFlags ?: flagsOf(entry))
        out.short(entry.localMethod ?: entry.method)
        out.short(entry.time)
        out.short(entry.date)
        out.int(entry.localCrc ?: entry.checksum.takeUnless { entry.hasDescriptor } ?: 0)
        out.uint(localSize(entry, entry.localCompressedSize ?: compressed.size.toLong()))
        out.uint(localSize(entry, entry.localSize ?: entry.data.size.toLong()))
        out.short(name.size)
        out.short(extra.size)
        out.append(name.toByteArray())
        out.append(extra)
        out.append(compressed.toByteArray())
        if (entry.hasDescriptor) descriptor(out, entry, compressed)
    }

    private fun localSize(entry: ZipEntryBuilder, size: Long): Long = when (entry.hasDescriptor) {
        true -> 0L
        false -> MAX_U32.takeIf { entry.isZip64 } ?: size
    }

    private fun zip64Local(entry: ZipEntryBuilder, compressed: ByteString): ByteArray {
        val extra = ByteStringBuilder()
        extra.short(ZIP64_EXTRA_ID)
        extra.short(LONG_SIZE * 2)
        extra.long(entry.localSize ?: entry.data.size.toLong())
        extra.long(entry.localCompressedSize ?: compressed.size.toLong())
        val bytes = extra.toByteString()
        return bytes.toByteArray()
    }

    private fun descriptor(out: ByteStringBuilder, entry: ZipEntryBuilder, compressed: ByteString) {
        out.int(DESCRIPTOR_SIGNATURE)
        out.int(entry.checksum)
        out.uint(compressed.size.toLong())
        out.uint(entry.data.size.toLong())
    }

    private fun central(out: ByteStringBuilder, entry: ZipEntryBuilder, offset: Long) {
        val compressedSize = entry.compressedSize ?: entry.compressed.size.toLong()
        val size = entry.size ?: entry.data.size.toLong()
        val headerOffset = entry.headerOffset ?: offset
        val zip64 = zip64Central(size = size, compressedSize = compressedSize, offset = headerOffset)
        val extra = (zip64.takeIf { entry.isZip64 } ?: ByteArray(0)) + entry.centralExtra.toByteArray()
        out.int(entry.centralSignature)
        out.short(VERSION)
        out.short(ZIP64_VERSION.takeIf { entry.isZip64 } ?: VERSION)
        out.short(flagsOf(entry))
        out.short(entry.method)
        out.short(entry.time)
        out.short(entry.date)
        out.int(entry.checksum)
        out.uint(MAX_U32.takeIf { entry.isZip64 } ?: compressedSize)
        out.uint(MAX_U32.takeIf { entry.isZip64 } ?: size)
        out.short(entry.rawName.size)
        out.short(extra.size)
        out.short(0)
        out.short(entry.disk)
        out.short(0)
        out.int(0)
        out.uint(MAX_U32.takeIf { entry.isZip64 } ?: headerOffset)
        out.append(entry.rawName.toByteArray())
        out.append(extra)
    }

    private fun flagsOf(entry: ZipEntryBuilder): Int =
        entry.flags or (ZipEntryBuilder.DESCRIPTOR_FLAG.takeIf { entry.hasDescriptor } ?: 0)

    private fun zip64Central(size: Long, compressedSize: Long, offset: Long): ByteArray {
        val extra = ByteStringBuilder()
        extra.short(ZIP64_EXTRA_ID)
        extra.short(LONG_SIZE * CENTRAL_ZIP64_FIELDS)
        extra.long(size)
        extra.long(compressedSize)
        extra.long(offset)
        val bytes = extra.toByteString()
        return bytes.toByteArray()
    }

    private fun zip64End(out: ByteStringBuilder, centralStart: Long, centralSize: Long) {
        val position = out.size.toLong()
        val count = zip64Entries ?: entries.size.toLong()
        out.int(ZIP64_END_SIGNATURE)
        val defaultRecordSize = ZIP64_RECORD_SIZE + zip64Extensible.size
        out.long(zip64RecordSize ?: defaultRecordSize)
        out.short(ZIP64_VERSION)
        out.short(ZIP64_VERSION)
        out.int(zip64Disk.toInt())
        out.int(0)
        out.long(count)
        out.long(count)
        out.long(centralSize)
        out.long(zip64CentralOffset ?: centralStart)
        out.append(zip64Extensible.toByteArray())
        out.int(ZIP64_LOCATOR_SIGNATURE)
        out.int(locatorDisk)
        out.long(zip64RecordOffset ?: position)
        out.int(locatorDisks)
    }

    private fun end(out: ByteStringBuilder, centralStart: Long, centralSize: Long) {
        val count = endEntries ?: (MAX_U16.takeIf { isZip64End } ?: entries.size)
        out.int(END_SIGNATURE)
        out.short(endDisk)
        out.short(0)
        out.short(endEntriesOnDisk ?: count)
        out.short(count)
        out.uint(endCentralSize ?: (MAX_U32.takeIf { isZip64End } ?: centralSize))
        out.uint(endCentralOffset ?: (MAX_U32.takeIf { isZip64End } ?: centralStart))
        out.short(endCommentLength ?: comment.size)
        out.append(comment.toByteArray())
    }

    private fun ByteStringBuilder.short(value: Int) {
        append(value.toByte())
        append((value ushr Byte.SIZE_BITS).toByte())
    }

    private fun ByteStringBuilder.int(value: Int) {
        short(value)
        short(value ushr Short.SIZE_BITS)
    }

    private fun ByteStringBuilder.uint(value: Long) {
        int(value.toInt())
    }

    private fun ByteStringBuilder.long(value: Long) {
        repeat(LONG_SIZE) { index -> append((value ushr index * Byte.SIZE_BITS and BYTE_MASK).toByte()) }
    }
}
