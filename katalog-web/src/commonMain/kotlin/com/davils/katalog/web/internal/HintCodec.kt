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

package com.davils.katalog.web.internal

import com.davils.katalog.core.path.RelativePath
import com.davils.katalog.core.provider.ProviderHint

internal object HintCodec {
    private const val TOUCHED: Char = 'T'
    private const val RESYNC_DEEP: Char = 'R'
    private const val RESYNC_FLAT: Char = 'r'
    private const val MOVED: Char = 'M'
    private const val SEPARATOR: Char = '\n'
    private const val MOVED_PARTS: Int = 2
    private const val MOVE_KIND: String = "moved"

    val RESYNC_ALL: ProviderHint = ProviderHint.Resync(RelativePath.EMPTY, isRecursive = true)

    private val touchingKinds: Set<String> = setOf("appeared", "disappeared", "modified")

    private val decoders: Map<Char, (String) -> ProviderHint?> = mapOf(
        TOUCHED to { body -> pathOf(body)?.let(ProviderHint::Touched) },
        RESYNC_DEEP to { body -> pathOf(body)?.let { path -> ProviderHint.Resync(path, isRecursive = true) } },
        RESYNC_FLAT to { body -> pathOf(body)?.let { path -> ProviderHint.Resync(path, isRecursive = false) } },
        MOVED to ::movedOf,
    )

    fun encoded(hint: ProviderHint): String = when (hint) {
        is ProviderHint.Touched -> "$TOUCHED${hint.path}"
        is ProviderHint.Resync -> "${resyncKind(hint.isRecursive)}${hint.path}"
        is ProviderHint.Moved -> "$MOVED${hint.from}$SEPARATOR${hint.to}"
    }

    fun decoded(message: String): ProviderHint? {
        val kind = message.firstOrNull() ?: return null
        return decoders[kind]?.invoke(message.substring(startIndex = 1))
    }

    fun observed(change: ObservedChange): ProviderHint {
        val path = change.path?.let(::pathOf)
        val from = change.movedFrom?.let(::pathOf)
        val moved = movedOrNull(source = from, target = path)
        val touched = path?.let(ProviderHint::Touched)
        val hint = moved.takeIf { change.type == MOVE_KIND } ?: touched.takeIf { change.type in touchingKinds }
        return hint ?: RESYNC_ALL
    }

    private fun movedOrNull(source: RelativePath?, target: RelativePath?): ProviderHint? {
        if (source == null || target == null) return null
        return ProviderHint.Moved(from = source, to = target)
    }

    private fun resyncKind(isRecursive: Boolean): Char = when (isRecursive) {
        true -> RESYNC_DEEP
        false -> RESYNC_FLAT
    }

    private fun movedOf(body: String): ProviderHint? {
        val parts = body.split(SEPARATOR)
        val parsed = parts.mapNotNull(::pathOf)
        val paths = parsed.takeIf { parsed.size == MOVED_PARTS && parts.size == MOVED_PARTS }
        return paths?.let { (source, target) -> ProviderHint.Moved(from = source, to = target) }
    }

    private fun pathOf(text: String): RelativePath? = RelativePath.parseOrNull(text)?.takeIf { path ->
        path.toString() == text
    }
}
