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

@file:OptIn(ExperimentalForeignApi::class, DavilsInternal::class)

package com.davils.katalog.files.internal.windows

import com.davils.katalog.files.internal.disk.Raw
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.windows.ACL_REVISION
import platform.windows.AddAccessAllowedAceEx
import platform.windows.CONTAINER_INHERIT_ACE
import platform.windows.CreateWellKnownSid
import platform.windows.FILE_ALL_ACCESS
import platform.windows.InitializeAcl
import platform.windows.InitializeSecurityDescriptor
import platform.windows.OBJECT_INHERIT_ACE
import platform.windows.SECURITY_DESCRIPTOR_MIN_LENGTH
import platform.windows.SECURITY_DESCRIPTOR_REVISION
import platform.windows.SECURITY_MAX_SID_SIZE
import platform.windows.SE_DACL_PROTECTED
import platform.windows.SetSecurityDescriptorControl
import platform.windows.SetSecurityDescriptorDacl
import platform.windows.WinCreatorOwnerRightsSid
import platform.windows._ACL
import platform.windows._SECURITY_ATTRIBUTES

@DavilsPlatformBinding
internal object WindowsSecurity {
    private const val ACL_SIZE: Int = 256

    fun <T> ownerOnly(
        isRequested: Boolean,
        isDirectory: Boolean,
        action: (CPointer<_SECURITY_ATTRIBUTES>?) -> Raw<T>
    ): Raw<T> {
        if (!isRequested) return action(null)
        return memScoped {
            val sid = allocArray<ByteVar>(SECURITY_MAX_SID_SIZE.toInt())
            val sidSize = alloc<UIntVar>()
            sidSize.value = SECURITY_MAX_SID_SIZE.toUInt()
            val acl = allocArray<ByteVar>(ACL_SIZE).reinterpret<_ACL>()
            val descriptor = allocArray<ByteVar>(SECURITY_DESCRIPTOR_MIN_LENGTH.toInt())
            val inheritance = (OBJECT_INHERIT_ACE or CONTAINER_INHERIT_ACE).takeIf { isDirectory } ?: 0
            val isBuilt = CreateWellKnownSid(WinCreatorOwnerRightsSid, null, sid, sidSize.ptr) != 0 &&
                InitializeAcl(acl, ACL_SIZE.toUInt(), ACL_REVISION.toUInt()) != 0 &&
                AddAccessAllowedAceEx(
                    acl,
                    ACL_REVISION.toUInt(),
                    inheritance.toUInt(),
                    FILE_ALL_ACCESS.toUInt(),
                    sid,
                ) != 0 &&
                InitializeSecurityDescriptor(descriptor, SECURITY_DESCRIPTOR_REVISION.toUInt()) != 0 &&
                SetSecurityDescriptorDacl(descriptor, 1, acl, 0) != 0 &&
                SetSecurityDescriptorControl(
                    descriptor,
                    SE_DACL_PROTECTED.toUShort(),
                    SE_DACL_PROTECTED.toUShort(),
                ) != 0
            val attributes = alloc<_SECURITY_ATTRIBUTES>()
            attributes.nLength = sizeOf<_SECURITY_ATTRIBUTES>().toUInt()
            attributes.lpSecurityDescriptor = descriptor
            attributes.bInheritHandle = 0
            when (isBuilt) {
                true -> action(attributes.ptr)
                false -> WindowsErrors.failed()
            }
        }
    }
}
