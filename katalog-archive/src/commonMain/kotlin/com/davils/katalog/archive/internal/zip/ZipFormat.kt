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

internal object ZipFormat {
    const val LOCAL_SIGNATURE: Int = 0x04034b50
    const val CENTRAL_SIGNATURE: Int = 0x02014b50
    const val END_SIGNATURE: Int = 0x06054b50
    const val ZIP64_END_SIGNATURE: Int = 0x06064b50
    const val ZIP64_LOCATOR_SIGNATURE: Int = 0x07064b50
    const val LOCAL_SIZE: Int = 30
    const val CENTRAL_SIZE: Int = 46
    const val END_SIZE: Int = 22
    const val ZIP64_END_SIZE: Int = 56
    const val ZIP64_END_LEADING: Int = 12
    const val ZIP64_LOCATOR_SIZE: Int = 20
    const val MAX_COMMENT: Int = 65_535
    const val MAX_U16: Int = 0xFFFF
    const val MAX_U32: Long = 0xFFFF_FFFFL
    const val ZIP64_EXTRA: Int = 0x0001
    const val TIMESTAMP_EXTRA: Int = 0x5455
    const val FLAG_ENCRYPTED: Int = 0x0001
    const val FLAG_DESCRIPTOR: Int = 0x0008
    const val FLAG_STRONG_ENCRYPTION: Int = 0x0040
    const val FLAG_UTF8: Int = 0x0800
    const val FLAG_MASKED_HEADER: Int = 0x2000
    const val ENCRYPTION_FLAGS: Int = FLAG_ENCRYPTED or FLAG_STRONG_ENCRYPTION or FLAG_MASKED_HEADER
    const val CHECKED_FLAGS: Int = ENCRYPTION_FLAGS or FLAG_DESCRIPTOR or FLAG_UTF8
    const val STORED: Int = 0
    const val DEFLATED: Int = 8
    const val DIRECTORY_SUFFIX: Char = '/'
}
