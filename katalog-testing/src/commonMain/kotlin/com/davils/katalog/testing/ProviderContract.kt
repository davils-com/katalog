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

import com.davils.katalog.core.provider.ProviderCapability
import com.davils.katalog.testing.contract.AppendingChecks
import com.davils.katalog.testing.contract.AtomicityChecks
import com.davils.katalog.testing.contract.AttributeChecks
import com.davils.katalog.testing.contract.ContractSubject
import com.davils.katalog.testing.contract.DeclarationChecks
import com.davils.katalog.testing.contract.LimitChecks
import com.davils.katalog.testing.contract.LinkChecks
import com.davils.katalog.testing.contract.ListingChecks
import com.davils.katalog.testing.contract.LockingChecks
import com.davils.katalog.testing.contract.MovingChecks
import com.davils.katalog.testing.contract.PermissionChecks
import com.davils.katalog.testing.contract.ReadingChecks
import com.davils.katalog.testing.contract.WatchingChecks
import com.davils.katalog.testing.contract.WritingChecks

/**
 * The contract every provider of a file system of Katalog keeps, as a list of checks a test suite runs.
 *
 * ```kotlin
 * class MyProviderContractTest : FunSpec({
 *     ProviderContract(MyFixture, setOf(ProviderCapability.Write)).checks().forEach { check ->
 *         test(check.toString()) { check.run() }
 *     }
 * })
 * ```
 *
 * Every provider gets the checks of the declaration, the attributes, the listings and the reads; each declared
 * capability adds its own: writes with their limits and their atomicity, appends, moves, watches, locks,
 * permissions and links. A check of a watched provider also writes, so a watchable provider of the contract is
 * writable. Every check starts from [ProviderSeed.STANDARD].
 *
 * @param fixture creates a fresh provider for every check.
 * @param capabilities the capabilities the provider declares; a check fails if it declares others.
 * @param chunkSize the size of the chunks the checks read in, positive; 8 by default.
 * @throws IllegalArgumentException if [chunkSize] is not positive.
 * @since 1.0.0
 */
public class ProviderContract(
    fixture: ProviderFixture,
    private val capabilities: Set<ProviderCapability>,
    chunkSize: Int = DEFAULT_CHUNK_SIZE,
) {
    init {
        require(chunkSize > 0) { "The chunk size of a contract must be positive" }
    }

    private val subject: ContractSubject = ContractSubject(fixture, chunkSize)

    /**
     * Returns the checks for the provider and its capabilities.
     *
     * @return the checks, each named and independent of the others.
     * @since 1.0.0
     */
    public fun checks(): List<ProviderCheck> {
        val checks = mutableListOf<ProviderCheck>()
        checks += DeclarationChecks(subject, capabilities).checks()
        checks += AttributeChecks(subject).checks()
        checks += ListingChecks(subject).checks()
        checks += ReadingChecks(subject).checks()
        if (ProviderCapability.Write in capabilities) checks += writingChecks()
        if (ProviderCapability.Move in capabilities) checks += MovingChecks(subject).checks()
        if (ProviderCapability.Watch in capabilities) checks += WatchingChecks(subject).checks()
        if (ProviderCapability.Lock in capabilities) checks += LockingChecks(subject).checks()
        if (ProviderCapability.Permissions in capabilities) checks += PermissionChecks(subject).checks()
        if (ProviderCapability.Links in capabilities) checks += LinkChecks(subject).checks()
        if (ProviderCapability.Append in capabilities) checks += AppendingChecks(subject).checks()
        return checks.toList()
    }

    private fun writingChecks(): List<ProviderCheck> = buildList {
        addAll(WritingChecks(subject).checks())
        addAll(LimitChecks(subject).checks())
        addAll(AtomicityChecks(subject).checks())
    }

    /**
     * Holds the defaults.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default size of the chunks the checks read in.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_CHUNK_SIZE: Int = 8
    }
}
