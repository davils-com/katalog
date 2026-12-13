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

import com.davils.katalog.testing.files.ContentChecks
import com.davils.katalog.testing.files.SafetyChecks

/**
 * The essential behaviour every backend of the disk of `katalog-files` keeps, as a list of checks a test suite runs
 * against a disk and the scratch directories its [FilesScratch] hands in.
 *
 * ```kotlin
 * class MyDiskTest : FunSpec({
 *     val disk = Disk(EmptyCoroutineContext)
 *     FilesContract { block -> disk.withTempDirectory { directory -> block(directory) } }.checks().forEach { check ->
 *         test(check.toString()) { check.run() }
 *     }
 * })
 * ```
 *
 * The checks write, read and append, replace a file atomically, create, delete, copy and move entries, bound a walk
 * by its depth, refuse to leave a confined directory through `..` and through a symbolic link, exclude a second lock
 * of a file, create entries for their owner only and name the error and the remedy of a failure. Each check works in
 * its own scratch directory and throws [ContractViolation], or the unexpected exception of the disk, when the disk
 * breaks the contract. A check of symbolic links needs a disk that may create them; on Windows it is skipped, because
 * creating a link there needs a privilege most processes lack. Permission bits are checked where the backend reports
 * POSIX attributes.
 *
 * The contract exists on the JVM and on Kotlin/Native, the targets of the disk.
 *
 * @param scratch hands every check a fresh directory of the disk under test.
 * @since 2.0.0
 */
public class FilesContract(private val scratch: FilesScratch) {
    /**
     * Returns the checks, each named and independent of the others.
     *
     * @return the checks.
     * @since 2.0.0
     */
    public fun checks(): List<ProviderCheck> = ContentChecks(scratch).checks() + SafetyChecks(scratch).checks()
}
