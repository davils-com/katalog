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

@file:OptIn(DavilsInternal::class)

package com.davils.katalog.web.internal

import com.davils.katalog.core.provider.ProviderHint
import com.davils.katalog.web.OpfsProviderConfiguration
import com.davils.katalog.web.WebLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.coroutines.flow.Flow

private const val CHANNEL: String = "channel:"
private const val MAX_OBSERVED_PATH: Int = WebLimits.MAX_DEPTH * (WebLimits.MAX_ENTRY_NAME_LENGTH + 1)

internal class OpfsHints(private val configuration: OpfsProviderConfiguration, private val seams: OpfsSeams) {
    private val fanout: HintFanout = HintFanout()
    private val lock: Guard = guard()
    private val channelName: String? = channelNameOf(configuration)
    private var port: BroadcastPort? = null
    private var isClosed: Boolean = false

    fun publish(hint: ProviderHint) {
        fanout.publish(hint)
        openPort()?.let { open -> postTo(open, hint) }
    }

    fun flowOf(root: OpfsDirectory): Flow<ProviderHint> = boundedFlow(
        capacity = WebLimits.MAX_PENDING_CHANGES,
        overflow = HintCodec.RESYNC_ALL,
    ) { offer ->
        val subscriptions = listOfNotNull(fanout.subscribe(offer), listenToTabs(offer), observe(root, offer))
        AutoCloseable { subscriptions.forEach(AutoCloseable::close) }
    }

    fun close() {
        val open = lock.locked {
            isClosed = true
            val current = port
            port = null
            current
        }
        open?.close()
    }

    private fun channelNameOf(configuration: OpfsProviderConfiguration): String? {
        val name = LockNames.of(namespace = configuration.namespace, resource = CHANNEL + configuration.root)
        return name?.takeIf { configuration.isBroadcasting }
    }

    private fun postTo(open: BroadcastPort, hint: ProviderHint) {
        val refused = Broadcasts.post(open, HintCodec.encoded(hint))
        if (refused == BrowserFailure.TooLarge) Broadcasts.post(open, HintCodec.encoded(HintCodec.RESYNC_ALL))
    }

    private fun openPort(): BroadcastPort? = lock.locked {
        val name = channelName?.takeUnless { isClosed }
        port ?: name?.let { found -> seams.broadcast.open(found).valueOrNull() }?.also { opened -> port = opened }
    }

    private fun listenToTabs(offer: (ProviderHint) -> Unit): AutoCloseable? {
        val listening = channelName?.let { name -> seams.broadcast.open(name).valueOrNull() }
        val isListening = listening?.listen(WebLimits.MAX_BROADCAST_LENGTH) { message ->
            HintCodec.decoded(message)?.let(offer)
        } == true
        if (!isListening) listening?.close()
        return listening?.takeIf { isListening }?.let { found -> AutoCloseable { found.close() } }
    }

    private fun observe(root: OpfsDirectory, offer: (ProviderHint) -> Unit): AutoCloseable? =
        seams.observers.takeIf { configuration.isObserving }?.observe(root, MAX_OBSERVED_PATH) { change ->
            offer(HintCodec.observed(change))
        }
}
