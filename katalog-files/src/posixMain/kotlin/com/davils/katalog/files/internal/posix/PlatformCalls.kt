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

import com.davils.katalog.files.FileStore
import com.davils.katalog.files.internal.disk.Raw
import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits

internal expect fun statOf(descriptor: Int): Raw<PosixStat>

internal expect fun changedMode(descriptor: Int, mode: Int): Raw<Unit>

internal expect fun synced(descriptor: Int, isMetadata: Boolean): Raw<Unit>

internal expect fun descriptionLockCommand(): Int

internal expect fun omittedTime(): Long

internal expect fun systemTemporaryDirectory(): String?

internal expect fun storeOf(path: String): Raw<FileStore>

internal expect fun isWatchNative(): Boolean

internal expect fun watched(path: String, isRecursive: Boolean, limits: WatchLimits): Raw<WatchHandle>
