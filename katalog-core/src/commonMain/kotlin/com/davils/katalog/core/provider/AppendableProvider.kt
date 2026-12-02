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

package com.davils.katalog.core.provider

import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath

/**
 * A provider that appends to files by writing only the new bytes, as a log needs.
 *
 * Unlike [WritableProvider.write] with [com.davils.katalog.core.file.WriteMode.Append], which keeps a write atomic by
 * copying the old content, an append through an [AppendChannel] costs only the bytes it adds. It is weaker in return:
 * a crash can lose what was not flushed and can leave the last append cut, but never touches what was flushed before.
 *
 * @since 1.1.0
 */
public interface AppendableProvider : WritableProvider {
    /**
     * Opens the file at [path] for appending, creating it empty and the directories above it if it is missing.
     *
     * The channel keeps appending to the file it opened, as far as the provider can follow it; where the file is
     * deleted, moved or replaced while the channel is open, what an append does depends on the provider.
     *
     * @param path the file; never the root.
     * @return the channel, [FileFailure.WrongKind] where a directory is, or [FileFailure.Unsupported] for the root.
     * @since 1.1.0
     */
    public suspend fun openAppend(path: RelativePath): ProviderResult<AppendChannel>
}
