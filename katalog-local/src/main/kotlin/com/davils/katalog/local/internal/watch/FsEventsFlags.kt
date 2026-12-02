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

package com.davils.katalog.local.internal.watch

internal object FsEventsFlags {
    const val MUST_SCAN_SUBDIRS: Int = 0x1
    const val USER_DROPPED: Int = 0x2
    const val KERNEL_DROPPED: Int = 0x4
    const val ROOT_CHANGED: Int = 0x20
    const val ITEM_CREATED: Int = 0x100
    const val ITEM_REMOVED: Int = 0x200
    const val ITEM_INODE_META_MOD: Int = 0x400
    const val ITEM_RENAMED: Int = 0x800
    const val ITEM_MODIFIED: Int = 0x1000
    const val ITEM_FINDER_INFO_MOD: Int = 0x2000
    const val ITEM_CHANGE_OWNER: Int = 0x4000
    const val ITEM_XATTR_MOD: Int = 0x8000
    const val ITEM_IS_FILE: Int = 0x10000
    const val ITEM_IS_DIR: Int = 0x20000

    const val DROPPED: Int = MUST_SCAN_SUBDIRS or USER_DROPPED or KERNEL_DROPPED
    const val ATTRIBUTES: Int = ITEM_INODE_META_MOD or ITEM_FINDER_INFO_MOD or ITEM_CHANGE_OWNER or ITEM_XATTR_MOD

    fun has(flags: Int, flag: Int): Boolean = flags and flag != 0
}
