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

import com.davils.katalog.archive.internal.Defect
import com.davils.katalog.archive.internal.corrupt

internal class ExtraFields private constructor(val zip64: ByteArray, val modifiedEpochSeconds: Long?) {
    fun zip64Cursor(): ByteCursor = ByteCursor(zip64, Defect.InvalidZip64)

    companion object {
        private const val MODIFICATION_FLAG: Int = 1
        private const val TIMESTAMP_SIZE: Int = 5

        fun parse(bytes: ByteArray): ExtraFields {
            val cursor = ByteCursor(bytes, Defect.InvalidExtraField)
            var zip64: ByteArray? = null
            var modified: Long? = null
            while (cursor.remaining > 0) {
                val id = cursor.u16()
                val data = cursor.bytes(cursor.u16())
                if (id == ZipFormat.ZIP64_EXTRA && zip64 != null) corrupt(Defect.InvalidZip64)
                if (id == ZipFormat.ZIP64_EXTRA) zip64 = data
                if (id == ZipFormat.TIMESTAMP_EXTRA) modified = timestampOf(data) ?: modified
            }
            return ExtraFields(zip64 = zip64 ?: ByteArray(0), modifiedEpochSeconds = modified)
        }

        private fun timestampOf(data: ByteArray): Long? {
            val hasModification = data.size >= TIMESTAMP_SIZE && data[0].toInt() and MODIFICATION_FLAG != 0
            val cursor = ByteCursor(data, Defect.InvalidExtraField)
            return cursor.takeIf { hasModification }?.let {
                cursor.skip(1)
                cursor.i32().toLong()
            }
        }
    }
}
