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

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FilePath
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.failed

private const val HEADER: Int = 8
private const val DATA_LENGTH: Int = 4
private const val SUBSTITUTE_OFFSET: Int = 8
private const val SUBSTITUTE_LENGTH: Int = 10
private const val PRINT_OFFSET: Int = 12
private const val PRINT_LENGTH: Int = 14
private const val FLAGS: Int = 16
private const val PATHS: Int = 20
private const val BYTE_MASK: Int = 0xFF
private const val NT_PREFIX: String = """\??\"""
private const val NT_UNC_PREFIX: String = """\??\UNC\"""
private const val UNC_PREFIX: String = """\\"""

internal object NtLinkRecord {
    fun of(target: FilePath): Raw<ByteArray> {
        val isRelative = target.rootPath == null
        val isUsable = !target.isEmpty && (isRelative || target.isAbsolute)
        val record = encoded(target.toString(), isRelative)?.takeIf { isUsable }
        return record?.let { bytes -> Raw.Ok(bytes) } ?: FileError.InvalidPath.failed()
    }

    fun encoded(target: String, isRelative: Boolean): ByteArray? {
        val substitute = target.takeIf { isRelative } ?: ntFormOf(target)
        val total = PATHS + (substitute.length + target.length) * Char.SIZE_BYTES
        if (total > NtConstants.REPARSE_SIZE) return null
        val bytes = ByteArray(total)
        put(bytes = bytes, offset = 0, value = NtConstants.TAG_SYMLINK, width = Int.SIZE_BYTES)
        put(bytes = bytes, offset = DATA_LENGTH, value = total - HEADER, width = Short.SIZE_BYTES)
        put(bytes = bytes, offset = SUBSTITUTE_OFFSET, value = 0, width = Short.SIZE_BYTES)
        put(bytes = bytes, offset = SUBSTITUTE_LENGTH, value = substitute.length * Char.SIZE_BYTES, width = 2)
        put(bytes = bytes, offset = PRINT_OFFSET, value = substitute.length * Char.SIZE_BYTES, width = 2)
        put(bytes = bytes, offset = PRINT_LENGTH, value = target.length * Char.SIZE_BYTES, width = 2)
        val flags = NtConstants.SYMLINK_FLAG_RELATIVE.takeIf { isRelative } ?: 0
        put(bytes = bytes, offset = FLAGS, value = flags, width = Int.SIZE_BYTES)
        (substitute + target).forEachIndexed { index, character ->
            put(bytes = bytes, offset = PATHS + index * Char.SIZE_BYTES, value = character.code, width = 2)
        }
        return bytes
    }

    private fun ntFormOf(target: String): String {
        val isUnc = target.startsWith(UNC_PREFIX)
        val local = NT_PREFIX + target
        return (NT_UNC_PREFIX + target.removePrefix(UNC_PREFIX)).takeIf { isUnc } ?: local
    }

    private fun put(bytes: ByteArray, offset: Int, value: Int, width: Int) {
        repeat(width) { index ->
            val shift = index * Byte.SIZE_BITS
            bytes[offset + index] = (value shr shift and BYTE_MASK).toByte()
        }
    }
}
