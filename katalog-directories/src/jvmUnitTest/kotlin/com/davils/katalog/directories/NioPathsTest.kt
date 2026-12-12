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

package com.davils.katalog.directories

import com.davils.katalog.files.PathStyle
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Path

private val local: PathStyle = PathStyle.current
private val other: PathStyle = PathStyle.entries.first { style -> style != local }
private val absolute: String = "/data/app".takeIf { local == PathStyle.Posix } ?: """C:\data\app"""
private val foreign: String = """C:\data""".takeIf { other == PathStyle.Windows } ?: "/data"

class NioPathsTest : FunSpec({
    context("a host path of the running system") {
        test("becomes the same path of java.nio and back") {
            val path = HostPath.parse(absolute, local)

            path.toNioPath() shouldBe Path.of(absolute)
            path.toNioPath().toHostPath() shouldBe path
        }
    }

    context("a host path of another system") {
        test("is refused by java.nio") {
            shouldThrow<IllegalArgumentException> { HostPath.parse(foreign, other).toNioPath() }
        }
    }

    context("a path of java.nio") {
        test("is refused when it is relative") {
            shouldThrow<IllegalArgumentException> { Path.of("relative").toHostPath() }
        }

        test("is refused when it climbs") {
            shouldThrow<IllegalArgumentException> { Path.of(absolute, "..", "x").toHostPath() }
        }
    }

    context("the facts of the JVM") {
        test("name the home and the temporary directory") {
            observedHome() shouldBe System.getProperty("user.home")
            observedTemporaryDirectory() shouldBe System.getProperty("java.io.tmpdir")
        }
    }
})
