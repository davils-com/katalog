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

import com.davils.katalog.core.file.FileFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val SAMPLES: Int = 15
private const val WINDOW: Int = 64
private const val FLIPS: Int = 200
private const val RECOVERED_AT: Int = 33

class OutcomeTest : FunSpec({
    context("an outcome") {
        test("is ok without a failure and the label of a failure otherwise") {
            Outcome.of(null) shouldBe Outcome.OK
            Outcome.of(FileFailure.NotFound) shouldBe "not_found"
            Outcome.isFault(null) shouldBe false
            Outcome.isFault(FileFailure.Overloaded) shouldBe true
        }
    }

    context("the health") {
        test("needs enough samples before it degrades") {
            val tracker = HealthTracker()
            repeat(SAMPLES) { tracker.record(isFault = true) }
            tracker.isDegraded() shouldBe false
            tracker.record(isFault = true)
            tracker.isDegraded() shouldBe true
            repeat(WINDOW) { tracker.record(isFault = false) }
            tracker.isDegraded() shouldBe false
        }

        test("tells the edge into degradation and out of it only once the faults fell below a quarter") {
            val tracker = HealthTracker()
            repeat(SAMPLES) { tracker.record(isFault = true) shouldBe HealthEdge.None }
            tracker.record(isFault = true) shouldBe HealthEdge.Degraded
            val hovering = (1..FLIPS).map { index -> tracker.record(isFault = index % 2 == 0) }
            hovering.toSet() shouldBe setOf(HealthEdge.None)
            val recovery = (1..WINDOW).map { tracker.record(isFault = false) }
            recovery.filter { edge -> edge != HealthEdge.None } shouldBe listOf(HealthEdge.Recovered)
            recovery.indexOf(HealthEdge.Recovered) shouldBe RECOVERED_AT
            tracker.isDegraded() shouldBe false
        }
    }
})
