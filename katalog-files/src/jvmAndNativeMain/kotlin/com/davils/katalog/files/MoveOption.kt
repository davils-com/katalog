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

package com.davils.katalog.files

/**
 * How [LocalFiles.move] moves, the counterpart of the move options of `java.nio.file.Files.move`.
 *
 * @since 2.0.0
 */
public enum class MoveOption {
    /**
     * Replace an existing target that is a file, a link or an empty directory.
     *
     * @since 2.0.0
     */
    ReplaceExisting,

    /**
     * Move with one atomic rename of the operating system, or fail with [FileError.CrossDevice]; without it a move to
     * another file store copies and deletes.
     *
     * @since 2.0.0
     */
    AtomicMove,
}
