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

import com.davils.kollect.core.Family
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.declare.FamilyBuilder
import com.davils.kollect.core.meter.Counter
import com.davils.kollect.core.meter.Gauge
import com.davils.kollect.core.meter.Timer
import kotlin.time.Duration

private const val SCHEME: String = "scheme"
private const val OPERATION: String = "operation"
private const val OUTCOME: String = "outcome"
private const val DIRECTION: String = "direction"
private const val REASON: String = "reason"
private const val STATE: String = "state"

internal class FileSystemMeters(registry: MeterRegistry) {
    private val operations: Family<Counter> = counterOf(
        registry = registry,
        metric = "katalog.operations",
        text = "The operations of a file system, by mount, operation and outcome.",
    ) { labelKeys(SCHEME, OPERATION, OUTCOME) }
    private val durations: Family<Timer> = timerOf(registry)
    private val bytes: Family<Counter> = counterOf(
        registry = registry,
        metric = "katalog.bytes",
        text = "The bytes a file system read, wrote and appended, by mount and direction.",
    ) { labelKeys(SCHEME, DIRECTION) }
    private val refusals: Family<Counter> = counterOf(
        registry = registry,
        metric = "katalog.refusals",
        text = "What a file system refused before or instead of a provider, by mount and reason.",
    ) { labelKeys(SCHEME, REASON) }
    private val watchers: Family<Gauge> = gaugeOf(
        registry = registry,
        metric = "katalog.watchers",
        text = "The watchers of a file system, by state.",
    ) { labelKeys(STATE) }
    private val nodes: Gauge = gaugeOf(
        registry = registry,
        metric = "katalog.snapshot.nodes",
        text = "The entries the snapshot of a file system holds.",
    ) { }.with()
    private val rejected: Gauge = gaugeOf(
        registry = registry,
        metric = "katalog.rejected_events",
        text = "The events of a file system that its event bus did not take.",
    ) { }.with()

    fun operation(scheme: String, operation: String, outcome: String, elapsed: Duration) {
        val counter = operations.with(scheme, operation, outcome)
        counter.increment()
        val timer = durations.with(scheme, operation, outcome)
        timer.record(elapsed)
    }

    fun transferred(scheme: String, direction: String, amount: Long) {
        val counter = bytes.with(scheme, direction)
        counter.add(amount)
    }

    fun refused(scheme: String, reason: String) {
        val counter = refusals.with(scheme, reason)
        counter.increment()
    }

    fun watchers(counts: Map<String, Int>) {
        counts.forEach { (state, count) ->
            val gauge = watchers.with(state)
            gauge.set(count.toDouble())
        }
    }

    fun nodes(count: Int) {
        nodes.set(count.toDouble())
    }

    fun rejected(count: Long) {
        rejected.set(count.toDouble())
    }

    private companion object {
        fun counterOf(
            registry: MeterRegistry,
            metric: String,
            text: String,
            labels: FamilyBuilder.() -> Unit,
        ): Family<Counter> {
            val registration = registry.counter(metric) {
                description = text
                labels()
            }
            return registration.family
        }

        fun gaugeOf(
            registry: MeterRegistry,
            metric: String,
            text: String,
            labels: FamilyBuilder.() -> Unit,
        ): Family<Gauge> {
            val registration = registry.gauge(metric) {
                description = text
                labels()
            }
            return registration.family
        }

        fun timerOf(registry: MeterRegistry): Family<Timer> {
            val registration = registry.timer("katalog.operation.duration") {
                description = "How long the operations of a file system took, by mount, operation and outcome."
                labelKeys(SCHEME, OPERATION, OUTCOME)
            }
            return registration.family
        }
    }
}
