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
import java.nio.file.FileSystems
import java.nio.file.Path

private const val WINDOWS_SEPARATOR: String = "\\"

/**
 * Returns this host path as a path of the default file system of the JVM.
 *
 * Only available on the JVM. The conversion reads nothing from the disk.
 *
 * @return the path of `java.nio`.
 * @throws IllegalArgumentException if the path is written in another [PathStyle] than the default file system of the
 * JVM uses.
 * @since 1.0.0
 */
public fun HostPath.toNioPath(): Path {
    require(style == nioStyle()) { "A path of style $style does not belong to the file system of this JVM" }
    return Path.of(toString())
}

/**
 * Returns this path of `java.nio` as a host path in the style of the default file system of the JVM.
 *
 * Only available on the JVM. The conversion reads nothing from the disk and keeps no link resolved: `..` is refused
 * rather than collapsed, because whether it leaves a symbolic link depends on the disk.
 *
 * @return the host path.
 * @throws IllegalArgumentException if the path is relative or breaks a rule of [HostPath], such as a name reserved by
 * Windows or a `..`.
 * @since 1.0.0
 */
public fun Path.toHostPath(): HostPath {
    require(isAbsolute) { "A host path is absolute, but this path is relative" }
    return HostPath.parse(toString(), nioStyle())
}

private fun nioStyle(): PathStyle {
    val isWindows = FileSystems.getDefault().separator == WINDOWS_SEPARATOR
    return PathStyle.Windows.takeIf { isWindows } ?: PathStyle.Posix
}
