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

package com.davils.katalog.core.log

/**
 * Builds the logging settings of a file system or a provider of Katalog, which a builder takes as its `logging`, such
 * as `fileSystem(scope) { logging = fileSystemLogging { logger = engine.logger("files") } }`.
 *
 * One setting may serve a file system and the providers of its mounts; each makes its own child loggers from it.
 *
 * @param configure sets the logger and the options.
 * @return the validated settings.
 * @throws com.davils.kore.core.validation.report.ValidationException if more than
 * [FileSystemLogging.MAXIMUM_SILENCED] schemes are silenced.
 * @since 1.2.0
 */
public fun fileSystemLogging(configure: FileSystemLoggingBuilder.() -> Unit): FileSystemLogging {
    val builder = FileSystemLoggingBuilder()
    builder.configure()
    return builder.build()
}
