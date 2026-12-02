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

package com.davils.katalog.directories.fixture

import com.davils.katalog.directories.StorageDirectories
import com.davils.katalog.directories.directories
import com.davils.knot.environment.Environment
import com.davils.knot.environment.environment
import com.davils.knot.platform.Host

internal fun resolved(
    host: Host,
    home: String?,
    variables: Map<String, String> = emptyMap(),
    temporary: String? = null,
): StorageDirectories = directories {
    application = "inventory"
    this.host = host
    this.home = home
    temporaryDirectory = temporary
    environment = environmentOf(variables)
}

internal fun environmentOf(variables: Map<String, String>): Environment = environment {
    variables.forEach { (name, value) -> variable(name = name, value = value) }
}
