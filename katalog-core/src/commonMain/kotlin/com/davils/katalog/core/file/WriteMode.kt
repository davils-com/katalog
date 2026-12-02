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

package com.davils.katalog.core.file

/**
 * How a write treats the content a file already has.
 *
 * @since 1.0.0
 */
public enum class WriteMode {
    /**
     * The new content replaces the old one; a file that is not there is created.
     *
     * @since 1.0.0
     */
    Replace,

    /**
     * The new content is added after the old one; a file that is not there is created.
     *
     * @since 1.0.0
     */
    Append,

    /**
     * The file is created and the write fails with [FileFailure.AlreadyExists] if something is already there.
     *
     * @since 1.0.0
     */
    CreateNew,
}
