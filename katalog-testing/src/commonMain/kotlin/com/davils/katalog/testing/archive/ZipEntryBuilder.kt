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
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString

/**
 * Declares one entry of a [ZipArchiveBuilder]: a valid stored entry by default, and every field of its local header
 * and of its record in the central directory open to a lie, such as a wrong checksum, a name that differs between
 * both headers or an offset that makes it overlap another entry.
 *
 * A builder is used once, inside [ZipArchiveBuilder.entry], and is not safe to share between threads.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ZipEntryBuilder internal constructor(name: String) {
    /**
     * The bytes of the name in the central directory and, unless [localName] is set, in the local header; the name
     * encoded as UTF-8 by default. Set them to write a name of code page 437 or invalid UTF-8.
     *
     * @since 1.0.0
     */
    public var rawName: ByteString = name.encodeToByteString()

    /**
     * The uncompressed content; empty by default.
     *
     * @since 1.0.0
     */
    public var data: ByteString = ByteString()

    /**
     * The compression method in both headers, [STORED] by default; any other number than [STORED] and [DEFLATED] writes
     * [data] as it is.
     *
     * @since 1.0.0
     */
    public var method: Int = STORED

    /**
     * The general purpose flags in both headers; the data descriptor flag is added when [hasDescriptor] is set.
     *
     * @since 1.0.0
     */
    public var flags: Int = 0

    /**
     * The compressed bytes written in place of [data] compressed by [method], or `null` to compress [data].
     *
     * @since 1.0.0
     */
    public var payload: ByteString? = null

    /**
     * The CRC-32 in both headers in place of the one of [data], or `null`.
     *
     * @since 1.0.0
     */
    public var crc: Int? = null

    /**
     * The CRC-32 of the local header alone, or `null` for the one of the central directory.
     *
     * @since 1.0.0
     */
    public var localCrc: Int? = null

    /**
     * The uncompressed size in the central directory in place of the size of [data], or `null`.
     *
     * @since 1.0.0
     */
    public var size: Long? = null

    /**
     * The compressed size in the central directory in place of the size of the payload, or `null`.
     *
     * @since 1.0.0
     */
    public var compressedSize: Long? = null

    /**
     * The uncompressed size of the local header alone, or `null` for the size of [data].
     *
     * @since 1.0.0
     */
    public var localSize: Long? = null

    /**
     * The compressed size of the local header alone, or `null` for the size of the payload.
     *
     * @since 1.0.0
     */
    public var localCompressedSize: Long? = null

    /**
     * The name of the local header alone, or `null` for [rawName].
     *
     * @since 1.0.0
     */
    public var localName: ByteString? = null

    /**
     * The compression method of the local header alone, or `null` for [method].
     *
     * @since 1.0.0
     */
    public var localMethod: Int? = null

    /**
     * The flags of the local header alone, or `null` for the flags of the central directory.
     *
     * @since 1.0.0
     */
    public var localFlags: Int? = null

    /**
     * The signature of the local header, [LOCAL_SIGNATURE] by default.
     *
     * @since 1.0.0
     */
    public var localSignature: Int = LOCAL_SIGNATURE

    /**
     * The signature of the record of the central directory, [CENTRAL_SIGNATURE] by default.
     *
     * @since 1.0.0
     */
    public var centralSignature: Int = CENTRAL_SIGNATURE

    /**
     * The extra field of the central directory, written behind the Zip64 field of [isZip64].
     *
     * @since 1.0.0
     */
    public var centralExtra: ByteString = ByteString()

    /**
     * The extra field of the local header, written behind the Zip64 field of [isZip64].
     *
     * @since 1.0.0
     */
    public var localExtra: ByteString = ByteString()

    /**
     * Whether the sizes and the offset move into Zip64 extra fields, with `0xFFFFFFFF` in their places.
     *
     * @since 1.0.0
     */
    public var isZip64: Boolean = false

    /**
     * Whether the entry sets the data descriptor flag, leaves the checksum and the sizes of its local header zero and
     * writes a data descriptor behind its data.
     *
     * @since 1.0.0
     */
    public var hasDescriptor: Boolean = false

    /**
     * The offset of the local header in the central directory in place of the real one, or `null`; two entries with one
     * offset overlap.
     *
     * @since 1.0.0
     */
    public var headerOffset: Long? = null

    /**
     * The number of the disk the entry starts on.
     *
     * @since 1.0.0
     */
    public var disk: Int = 0

    /**
     * The modification time in the format of MS-DOS.
     *
     * @since 1.0.0
     */
    public var time: Int = 0

    /**
     * The modification date in the format of MS-DOS, [DEFAULT_DATE] by default.
     *
     * @since 1.0.0
     */
    public var date: Int = DEFAULT_DATE

    /**
     * The content as UTF-8 text; setting it replaces [data].
     *
     * @since 1.0.0
     */
    public var text: String
        get() = data.decodeToString()
        set(value) {
            data = value.encodeToByteString()
        }

    internal val compressed: ByteString
        get() = payload ?: when (method == DEFLATED) {
            true -> DeflateStreams.fixed(data)
            false -> data
        }

    internal val checksum: Int get() = crc ?: crc32(data.toByteArray())

    /**
     * Compresses [data] with DEFLATE.
     *
     * @since 1.0.0
     */
    public fun deflated() {
        method = DEFLATED
    }

    /**
     * Sets the flag that marks the name as UTF-8.
     *
     * @since 1.0.0
     */
    public fun utf8() {
        flags = flags or UTF8_FLAG
    }

    /**
     * The methods, flags, signatures and the default date of an entry.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The method of an entry stored as it is.
         *
         * @since 1.0.0
         */
        public const val STORED: Int = 0

        /**
         * The method of an entry compressed with DEFLATE.
         *
         * @since 1.0.0
         */
        public const val DEFLATED: Int = 8

        /**
         * The signature of a local header.
         *
         * @since 1.0.0
         */
        public const val LOCAL_SIGNATURE: Int = 0x04034b50

        /**
         * The signature of a record of the central directory.
         *
         * @since 1.0.0
         */
        public const val CENTRAL_SIGNATURE: Int = 0x02014b50

        /**
         * The flag of a name encoded as UTF-8.
         *
         * @since 1.0.0
         */
        public const val UTF8_FLAG: Int = 0x0800

        /**
         * The flag of an entry followed by a data descriptor.
         *
         * @since 1.0.0
         */
        public const val DESCRIPTOR_FLAG: Int = 0x0008

        /**
         * The flag of an encrypted entry.
         *
         * @since 1.0.0
         */
        public const val ENCRYPTED_FLAG: Int = 0x0001

        /**
         * The date every entry carries by default, 1 January 2025 in the format of MS-DOS.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_DATE: Int = 0x5A21
    }
}
