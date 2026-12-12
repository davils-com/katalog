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

package com.davils.katalog.files.internal.jni

internal object WindowsNames {
    private const val EXTENDED: String = """\\?\"""
    private const val EXTENDED_UNC: String = """\\?\UNC\"""
    private const val UNC: String = "\\\\"
    private const val SEPARATOR: Char = '\\'
    private const val DRIVE_SEPARATOR: Char = ':'

    fun extended(path: String): String {
        val isExtended = path.startsWith(EXTENDED)
        val isUnc = !isExtended && path.startsWith(UNC)
        val isDrive = path.length > 2 && path[1] == DRIVE_SEPARATOR && path[2] == SEPARATOR
        val unc = (EXTENDED_UNC + path.removePrefix(UNC)).takeIf { isUnc }
        val drive = (EXTENDED + path).takeIf { isDrive }
        return path.takeIf { isExtended } ?: unc ?: drive ?: path
    }
}
