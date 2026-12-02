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

package com.davils.katalog.local.internal.provider

import com.davils.katalog.core.file.FileOperation
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult
import com.davils.katalog.local.internal.host.HostAppender
import com.davils.katalog.local.internal.host.done
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlin.coroutines.CoroutineContext

internal class LocalAppendChannel(private val appender: HostAppender, private val context: CoroutineContext) :
    AppendChannel {
    override val size: Long get() = appender.size

    override val isClosed: Boolean get() = appender.isClosed

    override suspend fun append(bytes: ByteString): ProviderResult<Unit> = withContext(context) {
        ProviderFailures.resultOf(appender.append(bytes.toByteArray()), FileOperation.Write)
    }

    override suspend fun flush(): ProviderResult<Unit> = withContext(context) {
        ProviderFailures.resultOf(appender.force(), FileOperation.Write)
    }

    override suspend fun close(): ProviderResult<Unit> = withContext(context) {
        val forced = when (appender.isClosed) {
            true -> done
            false -> appender.force()
        }
        appender.close()
        ProviderFailures.resultOf(forced, FileOperation.Write)
    }

    override fun toString(): String = "LocalAppendChannel(size=$size, isClosed=$isClosed)"
}
