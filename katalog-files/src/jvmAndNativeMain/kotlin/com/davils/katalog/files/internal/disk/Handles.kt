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

package com.davils.katalog.files.internal.disk

internal inline fun <T> DirectoryHandle.using(action: (DirectoryHandle) -> Raw<T>): Raw<T> = try {
    action(this)
} finally {
    close()
}

internal inline fun <T> FileHandle.using(action: (FileHandle) -> Raw<T>): Raw<T> = try {
    action(this)
} finally {
    close()
}
