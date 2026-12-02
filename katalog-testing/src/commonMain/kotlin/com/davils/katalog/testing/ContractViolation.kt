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

package com.davils.katalog.testing

/**
 * Thrown by a [ProviderCheck] when the provider under test breaks the contract of a provider.
 *
 * The message names what was expected and what was found; paths and contents appear as the check wrote them.
 *
 * @param message what the provider did wrong.
 * @since 1.0.0
 */
public class ContractViolation(message: String) : AssertionError(message)
