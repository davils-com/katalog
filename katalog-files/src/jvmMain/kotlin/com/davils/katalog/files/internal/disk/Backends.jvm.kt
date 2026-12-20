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

import com.davils.katalog.files.internal.jdk.JdkBackend
import com.davils.katalog.files.internal.jni.FilesNative
import com.davils.katalog.files.internal.jni.NativeBackends
import com.davils.knot.platform.Host

private val selected: FileBackend by lazy { NativeBackends.of(Host.current.system) { FilesNative.isLoaded } }

internal actual fun platformBackend(): FileBackend = selected

internal actual fun jdkBackend(): FileBackend? = JdkBackend
