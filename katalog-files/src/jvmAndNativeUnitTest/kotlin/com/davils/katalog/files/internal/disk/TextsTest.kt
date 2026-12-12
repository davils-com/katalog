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

package com.davils.katalog.files.internal.disk

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly

class TextsTest : FunSpec({
    context("splitting lines") {
        test("ends a line at a carriage return at the end") {
            Texts.lines("a\rb\r") shouldContainExactly listOf("a", "b")
        }

        test("takes a carriage return and a line feed as one break") {
            Texts.lines("a\r\nb") shouldContainExactly listOf("a", "b")
        }
    }
})
