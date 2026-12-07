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

package com.davils.katalog.core.internal.log

import com.davils.katalog.core.log.FileSystemLogging
import com.davils.kore.kheck.Logger

internal class FileSystemLog(settings: FileSystemLogging) {
    val writer: LogWriter = LogWriter(settings)
    private val notes: LogNotes? = writer.notesOrNull()

    val mounts: MountLog = MountLog(writer, notes)
    val watchers: WatcherLog = WatcherLog(writer)
    val access: AccessLog = AccessLog(writer)
    val appends: AppendLog = AppendLog(writer)
    val health: HealthLog = HealthLog(writer, notes)
    val resilience: Logger = writer.child("resilience")
}
