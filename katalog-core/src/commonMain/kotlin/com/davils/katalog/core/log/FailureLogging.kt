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

package com.davils.katalog.core.log

/**
 * How much of a failure the log of Katalog shows.
 *
 * @since 1.2.0
 */
public enum class FailureLogging {
    /**
     * The log shows only the type of a failure, as `error.type`, never its message or its stack. The default, because
     * the message of a failure of foreign code, such as a provider, an opener or an event bus, may carry paths, secrets
     * or personal data.
     *
     * @since 1.2.0
     */
    Type,

    /**
     * The log carries the failure itself, so the logger writes its type, its message, its stack, its causes and what
     * it suppressed. The logger escapes the text and masks the secrets it recognises; whatever else a message holds,
     * such as a path, reaches the log, so this is an opt-in.
     *
     * @since 1.2.0
     */
    Full,
}
