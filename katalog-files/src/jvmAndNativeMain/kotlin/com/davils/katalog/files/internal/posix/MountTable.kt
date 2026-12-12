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

package com.davils.katalog.files.internal.posix

private const val SEPARATOR: String = " - "
private const val MOUNT_POINT_FIELD: Int = 4
private const val ESCAPE: Char = '\\'
private const val OCTAL_DIGITS: Int = 3
private const val OCTAL: Int = 8
private const val ROOT: String = "/"

internal object MountTable {
    fun parse(text: String): List<Mount> {
        val mounts = text.lineSequence().mapNotNull(::mountOf)
        return mounts.toList()
    }

    fun find(mounts: List<Mount>, path: String): Mount? =
        mounts.filter { mount -> isBelow(path, mount.point) }.maxByOrNull { mount -> mount.point.length }

    private fun mountOf(line: String): Mount? {
        val [head, tail] = line.split(SEPARATOR, limit = 2).takeIf { parts -> parts.size == 2 } ?: return null
        val point = head.split(' ').getOrNull(MOUNT_POINT_FIELD)
        val fields = tail.split(' ')
        val type = fields.getOrNull(0)
        val source = fields.getOrNull(1)
        val isComplete = point != null && type != null && source != null
        return Mount(
            point = unescaped(point.orEmpty()),
            type = unescaped(type.orEmpty()),
            source = unescaped(source.orEmpty()),
        ).takeIf { isComplete }
    }

    private fun isBelow(path: String, point: String): Boolean {
        val isRoot = point == ROOT
        val isExact = path == point
        val isNested = path.startsWith(point) && path.getOrNull(point.length) == '/'
        return isRoot || isExact || isNested
    }

    private fun unescaped(text: String): String {
        if (ESCAPE !in text) return text
        val builder = StringBuilder()
        var index = 0
        while (index < text.length) {
            val isMarker = text[index] == ESCAPE && index + OCTAL_DIGITS < text.length
            val digits = text.substring(
                startIndex = index + 1,
                endIndex = minOf(a = text.length, b = index + 1 + OCTAL_DIGITS),
            )
            val code = digits.toIntOrNull(OCTAL).takeIf { isMarker }
            val isEscape = code != null
            val decoded = code?.toChar()
            builder.append(decoded ?: text[index])
            index += (OCTAL_DIGITS + 1).takeIf { isEscape } ?: 1
        }
        return builder.toString()
    }
}
