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

package com.davils.katalog.testing

import com.davils.katalog.files.DiskDirectory

/**
 * Hands a [FilesContract] an empty directory of the disk under test for one check.
 *
 * The directory belongs to the check alone; the scratch removes it with everything in it when [within] returns, so a
 * check leaves nothing behind, also when it fails. The disk of the directory is the disk the checks exercise.
 *
 * @since 2.0.0
 */
public fun interface FilesScratch {
    /**
     * Runs [block] with a fresh, empty directory and removes the directory afterwards.
     *
     * @param block the check, given the directory.
     * @since 2.0.0
     */
    public suspend fun within(block: suspend (DiskDirectory) -> Unit)
}
