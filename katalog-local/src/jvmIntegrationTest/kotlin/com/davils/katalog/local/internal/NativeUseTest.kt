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

package com.davils.katalog.local.internal

import com.davils.katalog.local.internal.fixture.ChildJvm
import com.davils.katalog.local.internal.fixture.Disks
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val NAME: String = "data"
private const val LOADER: String = "KreateNativeLoader"

private fun outputOf(scenario: String): String =
    ChildJvm.start(scenario, Disks.temporary("katalog-native"), NAME).use { child ->
        withClue({ child.output() }) { child.awaitMarker() shouldBe true }
        child.output()
    }

class NativeUseTest : FunSpec({
    context("the warning of the JDK about native access").config(enabledIf = { Disks.isConfined }) {
        test("appears when a disk loads the native library") {
            outputOf("native") shouldContain LOADER
        }

        test("never appears for a disk that runs on the JDK") {
            outputOf("jdk") shouldNotContain LOADER
        }
    }
})
