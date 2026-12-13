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

package com.davils.katalog.files.internal.jni

import com.davils.katalog.files.FileError
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val UNKNOWN: Int = 9_999

class ErrnosTest : FunSpec({
    context("the errno table of Linux") {
        val errnos = LinuxErrnos.errnos

        test("names the error of every known errno") {
            errnos.errorOf(LinuxErrnos.ENOENT) shouldBe FileError.NotFound
            errnos.errorOf(LinuxErrnos.EEXIST) shouldBe FileError.AlreadyExists
            errnos.errorOf(LinuxErrnos.ENOTDIR) shouldBe FileError.NotDirectory
            errnos.errorOf(LinuxErrnos.EISDIR) shouldBe FileError.IsDirectory
            errnos.errorOf(LinuxErrnos.ENOTEMPTY) shouldBe FileError.NotEmpty
            errnos.errorOf(LinuxErrnos.EACCES) shouldBe FileError.AccessDenied
            errnos.errorOf(LinuxErrnos.EPERM) shouldBe FileError.AccessDenied
            errnos.errorOf(LinuxErrnos.ELOOP) shouldBe FileError.LinkLoop
            errnos.errorOf(LinuxErrnos.EMLINK) shouldBe FileError.LinkLoop
            errnos.errorOf(LinuxErrnos.EAGAIN) shouldBe FileError.Locked
            errnos.errorOf(LinuxErrnos.EBUSY) shouldBe FileError.Busy
            errnos.errorOf(LinuxErrnos.ETXTBSY) shouldBe FileError.Busy
            errnos.errorOf(LinuxErrnos.ENOSPC) shouldBe FileError.NoSpace
            errnos.errorOf(LinuxErrnos.EDQUOT) shouldBe FileError.NoSpace
            errnos.errorOf(LinuxErrnos.EROFS) shouldBe FileError.ReadOnlyStore
            errnos.errorOf(LinuxErrnos.EXDEV) shouldBe FileError.CrossDevice
            errnos.errorOf(LinuxErrnos.ENAMETOOLONG) shouldBe FileError.NameTooLong
            errnos.errorOf(LinuxErrnos.EBADF) shouldBe FileError.Closed
            errnos.errorOf(LinuxErrnos.ENOSYS) shouldBe FileError.Unsupported
            errnos.errorOf(LinuxErrnos.EOPNOTSUPP) shouldBe FileError.Unsupported
            errnos.errorOf(LinuxErrnos.EINVAL) shouldBe FileError.InvalidPath
        }

        test("knows the codes the bindings react to") {
            errnos.interrupted shouldBe LinuxErrnos.EINTR
            errnos.again shouldBe LinuxErrnos.EAGAIN
            errnos.noCall shouldBe LinuxErrnos.ENOSYS
            errnos.invalid shouldBe LinuxErrnos.EINVAL
            errnos.denied shouldBe LinuxErrnos.EACCES
            errnos.badDescriptor shouldBe LinuxErrnos.EBADF
            errnos.readOnly shouldBe LinuxErrnos.EROFS
            errnos.linkRefusals shouldBe setOf(LinuxErrnos.EPERM, LinuxErrnos.EOPNOTSUPP, LinuxErrnos.EXDEV)
        }
    }

    context("the errno table of macOS") {
        val errnos = MacosErrnos.errnos

        test("names the error of every known errno") {
            errnos.errorOf(MacosErrnos.ENOENT) shouldBe FileError.NotFound
            errnos.errorOf(MacosErrnos.EEXIST) shouldBe FileError.AlreadyExists
            errnos.errorOf(MacosErrnos.ENOTDIR) shouldBe FileError.NotDirectory
            errnos.errorOf(MacosErrnos.EISDIR) shouldBe FileError.IsDirectory
            errnos.errorOf(MacosErrnos.ENOTEMPTY) shouldBe FileError.NotEmpty
            errnos.errorOf(MacosErrnos.EACCES) shouldBe FileError.AccessDenied
            errnos.errorOf(MacosErrnos.EPERM) shouldBe FileError.AccessDenied
            errnos.errorOf(MacosErrnos.ELOOP) shouldBe FileError.LinkLoop
            errnos.errorOf(MacosErrnos.EMLINK) shouldBe FileError.LinkLoop
            errnos.errorOf(MacosErrnos.EAGAIN) shouldBe FileError.Locked
            errnos.errorOf(MacosErrnos.EBUSY) shouldBe FileError.Busy
            errnos.errorOf(MacosErrnos.ETXTBSY) shouldBe FileError.Busy
            errnos.errorOf(MacosErrnos.ENOSPC) shouldBe FileError.NoSpace
            errnos.errorOf(MacosErrnos.EDQUOT) shouldBe FileError.NoSpace
            errnos.errorOf(MacosErrnos.EROFS) shouldBe FileError.ReadOnlyStore
            errnos.errorOf(MacosErrnos.EXDEV) shouldBe FileError.CrossDevice
            errnos.errorOf(MacosErrnos.ENAMETOOLONG) shouldBe FileError.NameTooLong
            errnos.errorOf(MacosErrnos.EBADF) shouldBe FileError.Closed
            errnos.errorOf(MacosErrnos.ENOSYS) shouldBe FileError.Unsupported
            errnos.errorOf(MacosErrnos.ENOTSUP) shouldBe FileError.Unsupported
            errnos.errorOf(MacosErrnos.EOPNOTSUPP) shouldBe FileError.Unsupported
            errnos.errorOf(MacosErrnos.EINVAL) shouldBe FileError.InvalidPath
        }

        test("differs from Linux where the systems number errors differently") {
            errnos.again shouldBe MacosErrnos.EAGAIN
            errnos.noCall shouldBe MacosErrnos.ENOSYS
            errnos.interrupted shouldBe MacosErrnos.EINTR
            errnos.linkRefusals shouldBe
                setOf(MacosErrnos.EPERM, MacosErrnos.ENOTSUP, MacosErrnos.EOPNOTSUPP, MacosErrnos.EXDEV)
            errnos.errorOf(LinuxErrnos.ENOTEMPTY) shouldBe FileError.Failed
            LinuxErrnos.errnos.errorOf(MacosErrnos.ENOTEMPTY) shouldBe FileError.Failed
        }
    }

    context("failing with an errno") {
        test("falls back to a generic failure and keeps the code") {
            LinuxErrnos.errnos.errorOf(UNKNOWN) shouldBe FileError.Failed
            val unknown = LinuxErrnos.errnos.failed(UNKNOWN)
            val missing = MacosErrnos.errnos.failed(MacosErrnos.ENOENT)

            unknown.error shouldBe FileError.Failed
            unknown.code shouldBe UNKNOWN
            missing.error shouldBe FileError.NotFound
            missing.code shouldBe MacosErrnos.ENOENT
        }
    }
})
