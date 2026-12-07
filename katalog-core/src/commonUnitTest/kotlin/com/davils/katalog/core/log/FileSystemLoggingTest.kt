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

import com.davils.katalog.core.FileSystemBuilder
import com.davils.katalog.core.FileSystemViolationCodes
import com.davils.katalog.core.fixture.BrokenLogger
import com.davils.katalog.core.fixture.MEMORY
import com.davils.katalog.core.fixture.OTHER
import com.davils.katalog.core.fixture.RecordingLogger
import com.davils.katalog.core.path.Scheme
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.kheck.Logger
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

private fun schemes(count: Int): List<Scheme> = List(count) { index -> Scheme.of("s$index") }

private fun keptBuilder(): FileSystemLoggingBuilder {
    var kept: FileSystemLoggingBuilder? = null
    fileSystemLogging { kept = this }
    return checkNotNull(kept)
}

class FileSystemLoggingTest : FunSpec({
    test("is safe by default") {
        val defaults = fileSystemLogging { }
        defaults shouldBe FileSystemLogging.None
        defaults.hashCode() shouldBe FileSystemLogging.None.hashCode()
        defaults.logger shouldBe Logger.None
        defaults.failures shouldBe FailureLogging.Type
        defaults.arePrincipalsLogged shouldBe false
        defaults.silenced shouldBe emptySet()
        FileSystemBuilder(CoroutineScope(Job())).logging shouldBe FileSystemLogging.None
    }

    test("keeps every setting and silences until a scheme is unsilenced") {
        val logger = RecordingLogger()
        val logging = fileSystemLogging {
            this.logger = logger
            failures = FailureLogging.Full
            arePrincipalsLogged = true
            silence(MEMORY)
            silence(OTHER)
            unsilence(OTHER)
        }
        logging.logger shouldBe logger
        logging.failures shouldBe FailureLogging.Full
        logging.arePrincipalsLogged shouldBe true
        logging.silenced shouldBe setOf(MEMORY)
        logging shouldNotBe FileSystemLogging.None
        logging.toString() shouldBe
            "FileSystemLogging(logger=katalog, failures=Full, arePrincipalsLogged=true, silenced=1)"
        FileSystemLogging.None.toString() shouldBe
            "FileSystemLogging(logger=, failures=Type, arePrincipalsLogged=false, silenced=0)"
    }

    test("silences schemes up to its limit") {
        fileSystemLogging {
            schemes(FileSystemLogging.MAXIMUM_SILENCED).forEach { scheme -> silence(scheme) }
        }.silenced.size shouldBe FileSystemLogging.MAXIMUM_SILENCED
        val refused = shouldThrow<ValidationException> {
            fileSystemLogging { schemes(FileSystemLogging.MAXIMUM_SILENCED + 1).forEach { scheme -> silence(scheme) } }
        }
        refused.report.violations.map { violation -> violation.code.value } shouldContain
            FileSystemViolationCodes.TOO_MANY.value
    }

    test("is declared once in a file system and refuses changes once built") {
        val builder = FileSystemBuilder(CoroutineScope(Job()))
        builder.logging { failures = FailureLogging.Full }
        builder.logging.failures shouldBe FailureLogging.Full
        builder.logging { }
        builder.validate().violations.size shouldBe 1
        val closed = keptBuilder()
        shouldThrow<IllegalStateException> { closed.logger = Logger.None }
        shouldThrow<IllegalStateException> { closed.failures = FailureLogging.Full }
        shouldThrow<IllegalStateException> { closed.arePrincipalsLogged = true }
        shouldThrow<IllegalStateException> { closed.silence(MEMORY) }
        shouldThrow<IllegalStateException> { closed.unsilence(MEMORY) }
    }

    test("tells other values apart and shows a logger that cannot tell its name") {
        val nameless = fileSystemLogging {
            logger = BrokenLogger(isNameBroken = true) { IllegalStateException("nameless") }
        }
        nameless.toString() shouldBe
            "FileSystemLogging(logger=?, failures=Type, arePrincipalsLogged=false, silenced=0)"
        FileSystemLogging.None shouldNotBe FailureLogging.Type
    }
})
