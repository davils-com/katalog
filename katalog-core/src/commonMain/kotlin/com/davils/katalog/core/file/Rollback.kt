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

package com.davils.katalog.core.file

/**
 * What became of the changes an operation that did not complete had already made.
 *
 * @since 1.0.0
 */
public enum class Rollback {
    /**
     * The operation cannot undo what it did, such as a recursive deletion; the report lists what is left.
     *
     * @since 1.0.0
     */
    NotPossible,

    /**
     * Everything the operation had changed was undone.
     *
     * @since 1.0.0
     */
    Completed,

    /**
     * Undoing failed in part; the entries the report lists may be left behind.
     *
     * @since 1.0.0
     */
    Failed,
}
