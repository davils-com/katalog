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

import com.davils.katalog.core.file.FileAttributes
import com.davils.katalog.core.file.FileFailure
import com.davils.katalog.core.path.RelativePath

/**
 * A provider that moves entries within itself in one step.
 *
 * @since 1.0.0
 */
public interface MovableProvider : FileProvider {
    /**
     * Moves the entry at [source], with everything below it, to [target], creating the directories above [target].
     *
     * A move is atomic: afterwards the entry is at [target] and nothing is at [source], or nothing changed.
     *
     * @param source the entry to move.
     * @param target where it goes.
     * @param isOverwriting whether an entry at [target] is replaced; a directory there must be empty.
     * @return the attributes of the moved entry, [FileFailure.NotFound], [FileFailure.AlreadyExists],
     * [FileFailure.NotEmpty] or [FileFailure.TargetInsideSource] if [target] lies in [source] or is the root.
     * @since 1.0.0
     */
    public suspend fun move(
        source: RelativePath,
        target: RelativePath,
        isOverwriting: Boolean,
    ): ProviderResult<FileAttributes>
}
