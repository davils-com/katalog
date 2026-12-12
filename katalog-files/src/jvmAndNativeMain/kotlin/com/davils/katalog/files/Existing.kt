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

package com.davils.katalog.files

/**
 * What a write does when its file exists already, declared with `ifExists` in [WriteOptions].
 *
 * @since 2.0.0
 */
public enum class Existing {
    /**
     * Replace the file with the new content at once; the default.
     *
     * @since 2.0.0
     */
    Replace,

    /**
     * Fail with [FileError.AlreadyExists] and leave the file as it is; the check and the write are one rename of the
     * operating system, so no other writer slips in between.
     *
     * @since 2.0.0
     */
    Fail,

    /**
     * Keep the file as it is and write nothing, as [DiskFile.writeIfAbsent] does.
     *
     * @since 2.0.0
     */
    Keep,
}
