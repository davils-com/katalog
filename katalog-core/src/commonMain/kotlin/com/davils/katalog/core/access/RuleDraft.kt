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

package com.davils.katalog.core.access

import com.davils.katalog.core.file.FileOperation

internal data class RuleDraft(
    val pattern: String,
    val operations: Set<FileOperation>,
    val effect: AccessEffect,
    val subject: AccessSubject,
) {
    companion object {
        fun of(
            pattern: String,
            operations: Array<out FileOperation>,
            effect: AccessEffect,
            subject: AccessSubject,
        ): RuleDraft {
            val covered = operations.toSet().ifEmpty { FileOperation.entries.toSet() }
            return RuleDraft(pattern = pattern, operations = covered, effect = effect, subject = subject)
        }
    }
}
