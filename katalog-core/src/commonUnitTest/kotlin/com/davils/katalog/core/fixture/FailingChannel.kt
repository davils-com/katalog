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

package com.davils.katalog.core.fixture

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.provider.AppendChannel
import com.davils.katalog.core.provider.ProviderResult

class FailingChannel(private val channel: AppendChannel) : AppendChannel by channel {
    override suspend fun flush(): ProviderResult<Unit> = ProviderResult.Failure(NO_FLUSH)

    override suspend fun close(): ProviderResult<Unit> {
        channel.close()
        return ProviderResult.Failure(NO_FLUSH)
    }

    companion object {
        val NO_FLUSH: FileFailure = FileFailure.Unavailable("no flush")
    }
}
