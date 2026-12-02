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

package com.davils.katalog.core.internal.telemetry

internal enum class OperationName(val label: String) {
    Stat("stat"),
    Entry("entry"),
    List("list"),
    Read("read"),
    Write("write"),
    CreateDirectory("create_directory"),
    Delete("delete"),
    Copy("copy"),
    Move("move"),
    Lock("lock"),
    Permissions("permissions"),
    SetPermissions("set_permissions"),
    Owner("owner"),
    CreateLink("create_link"),
    ReadLink("read_link"),
    Refresh("refresh"),
    Watch("watch"),
    OpenArchive("open_archive"),
    OpenAppender("open_appender"),
    Append("append"),
    Flush("flush"),
    Rotate("rotate"),
}
