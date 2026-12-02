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

package com.davils.katalog.core.internal.runtime

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.file.Rollback
import com.davils.katalog.core.limit.FileLimits
import com.davils.katalog.core.limit.FileSystemLimits
import com.davils.katalog.core.path.Path
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ReportTest : FunSpec({
    context("a report") {
        test("keeps the first failures and counts the rest") {
            val report = Report(FileOperation.Delete, FileLimits.DEFAULT)
            repeat(
                FileSystemLimits.MAX_REPORTED_FAILURES + 2,
            ) { report.failed(Path.parse("memory://a"), FileFailure.NotFound) }
            report.isClean shouldBe false
            val incomplete = report.incomplete(Rollback.NotPossible)
            incomplete.failures.size shouldBe FileSystemLimits.MAX_REPORTED_FAILURES
            incomplete.omitted shouldBe 2
        }
    }
})
