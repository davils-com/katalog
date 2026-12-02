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

package com.davils.katalog.local.internal.windows

import com.davils.katalog.local.internal.binding.NativeHandle
import com.davils.katalog.local.internal.host.HostFailure
import com.davils.katalog.local.internal.host.HostResult
import com.davils.katalog.local.internal.host.NodeAttributes
import com.davils.katalog.local.internal.host.NodeIdentity
import com.davils.katalog.local.internal.host.done
import com.davils.katalog.local.internal.host.failed
import com.davils.katalog.local.internal.host.map
import com.davils.katalog.local.internal.host.then
import com.davils.katalog.local.internal.host.valueOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.platform.NativeResult
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

private const val PATH_CHARACTERS: Int = 32_768
private const val DIRECTORY_BUFFER: Int = 64 * 1_024
private const val SID_CHARACTERS: Int = 256
private const val SPECIAL_NAMES: Int = 2

internal class WindowsCalls(val api: WindowsFileApi) {
    private val objectAttributes = AtomicInteger(
        WindowsConstants.OBJ_CASE_INSENSITIVE or WindowsConstants.OBJ_DONT_REPARSE,
    )

    fun handleOf(result: NativeResult): HostResult<NativeHandle> {
        if (!result.isSuccess) return failureOf(result).failed()
        return HostResult.Ok(NativeHandle(result.value) { handle -> api.close(handle) })
    }

    fun unitOf(result: NativeResult): HostResult<Unit> = done.takeIf { result.isSuccess } ?: failureOf(result).failed()

    fun failureOf(result: NativeResult): HostFailure = WindowsErrors.of(result.errorCode)

    fun opened(
        parent: NativeHandle,
        name: String,
        request: OpenRequest,
        descriptor: String?,
    ): HostResult<NativeHandle> {
        val wide = WideText.of(name)
        val security = WideText.of(descriptor.orEmpty())
        val first = openWith(parent = parent, name = wide, request = request, security = security)
        val isRefusedFlag = !first.isSuccess &&
            first.errorCode == WindowsConstants.ERROR_INVALID_PARAMETER &&
            objectAttributes.get() and WindowsConstants.OBJ_DONT_REPARSE != 0
        if (!isRefusedFlag) return handleOf(first)
        objectAttributes.set(WindowsConstants.OBJ_CASE_INSENSITIVE)
        return handleOf(openWith(parent = parent, name = wide, request = request, security = security))
    }

    fun stat(handle: NativeHandle): HostResult<WindowsStat> {
        val buffer = ByteBuffer.allocateDirect(WindowsRecords.STAT_SIZE)
        val result = api.stat(handle.value, buffer)
        return unitOf(result).then { decoded(WindowsRecords.stat(buffer, WindowsRecords.STAT_SIZE)) }
    }

    fun identity(handle: NativeHandle): HostResult<NodeIdentity> {
        val buffer = ByteBuffer.allocateDirect(WindowsRecords.IDENTITY_SIZE)
        val result = api.identify(handle.value, buffer)
        return unitOf(result).then { decoded(WindowsRecords.identity(buffer, WindowsRecords.IDENTITY_SIZE)) }
    }

    fun attributes(handle: NativeHandle): HostResult<NodeAttributes> =
        stat(handle).then { stat -> identity(handle).map { identity -> stat.toAttributes(identity) } }

    fun ownedAttributes(handle: NativeHandle): HostResult<NodeAttributes> {
        val owner = owner(handle).valueOrNull()
        return attributes(handle).map { found -> found.copy(owner = owner) }
    }

    fun finalPath(handle: NativeHandle): HostResult<String> {
        val buffer = ByteBuffer.allocateDirect(PATH_CHARACTERS * Char.SIZE_BYTES)
        val result = api.finalPath(handle.value, buffer, PATH_CHARACTERS)
        val isFitting = result.isSuccess && result.value in 1 until PATH_CHARACTERS
        if (!isFitting) return (failureOf(result).takeIf { !result.isSuccess } ?: HostFailure.Io).failed()
        return HostResult.Ok(WideText.decode(buffer, offset = 0, characters = result.value.toInt()))
    }

    fun userSid(): HostResult<String> = sidOf { buffer -> api.currentUserSid(buffer, SID_CHARACTERS) }

    fun owner(handle: NativeHandle): HostResult<String> =
        sidOf { buffer -> api.ownerSid(handle = handle.value, buffer = buffer, length = SID_CHARACTERS) }

    private fun sidOf(read: (ByteBuffer) -> NativeResult): HostResult<String> {
        val buffer = ByteBuffer.allocateDirect(SID_CHARACTERS * Char.SIZE_BYTES)
        val result = read(buffer)
        val isFitting = result.isSuccess && result.value in 1 until SID_CHARACTERS
        if (!isFitting) return (failureOf(result).takeIf { !result.isSuccess } ?: HostFailure.Io).failed()
        return HostResult.Ok(WideText.decode(buffer, offset = 0, characters = result.value.toInt()))
    }

    fun names(handle: NativeHandle, limit: Int): HostResult<List<String>> = namesFrom(
        handle = handle,
        limit = limit,
        buffer = ByteBuffer.allocateDirect(DIRECTORY_BUFFER),
        found = emptyList(),
        restart = true,
    )

    private tailrec fun namesFrom(
        handle: NativeHandle,
        limit: Int,
        buffer: ByteBuffer,
        found: List<String>,
        restart: Boolean,
    ): HostResult<List<String>> {
        val result = api.readDirectory(
            handle = handle.value,
            buffer = buffer,
            length = DIRECTORY_BUFFER,
            restart = restart,
        )
        val page = pageOf(result, buffer)
        val names = page.valueOrNullList()?.let { more -> found + more }
        if (names == null || names.size > limit + SPECIAL_NAMES || page.isLast) return finished(page, names, limit)
        return namesFrom(handle = handle, limit = limit, buffer = buffer, found = names, restart = false)
    }

    private fun pageOf(result: NativeResult, buffer: ByteBuffer): Page {
        if (result.isSuccess) return decodedPage(buffer)
        val isEnd = result.errorCode == WindowsConstants.ERROR_NO_MORE_FILES
        return Page(
            HostResult.Ok(emptyList()),
            isLast = true,
        ).takeIf { isEnd } ?: Page(failureOf(result).failed(), isLast = true)
    }

    private fun decodedPage(buffer: ByteBuffer): Page {
        val names = WindowsRecords.names(
            buffer,
            DIRECTORY_BUFFER,
        ) ?: return Page(HostFailure.Io.failed(), isLast = true)
        return Page(HostResult.Ok(names), isLast = false)
    }

    private fun finished(page: Page, names: List<String>?, limit: Int): HostResult<List<String>> {
        val visible = names?.filterNot { name -> name == "." || name == ".." }
        if (visible == null) return page.result
        return HostResult.Ok(visible).takeIf { visible.size <= limit } ?: HostFailure.TooLarge.failed()
    }

    private fun openWith(parent: NativeHandle, name: WideText, request: OpenRequest, security: WideText): NativeResult =
        api.openBeneath(
            parent = parent.value,
            name = name.buffer,
            nameLength = name.length,
            request = request.copy(objectAttributes = objectAttributes.get()),
            descriptor = security.buffer,
            descriptorLength = security.length,
        )

    private fun <T> decoded(value: T?): HostResult<T> {
        if (value == null) return HostFailure.Io.failed()
        return HostResult.Ok(value)
    }

    private class Page(val result: HostResult<List<String>>, val isLast: Boolean) {
        fun valueOrNullList(): List<String>? = (result as? HostResult.Ok)?.value
    }
}
