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

package com.davils.katalog.local.internal.host

internal enum class OpenMode(
    val isWriting: Boolean,
    val isCreating: Boolean,
    val isExclusive: Boolean,
    val isAppending: Boolean = false,
) {
    Read(isWriting = false, isCreating = false, isExclusive = false),
    ReadWrite(isWriting = true, isCreating = false, isExclusive = false),
    CreateNew(isWriting = true, isCreating = true, isExclusive = true),
    OpenOrCreate(isWriting = true, isCreating = true, isExclusive = false),
    Append(isWriting = true, isCreating = true, isExclusive = false, isAppending = true),
}
