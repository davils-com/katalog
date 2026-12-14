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

package com.davils.katalog.archive

/**
 * Why an entry of an archive was skipped instead of shown.
 *
 * An archive with unsafe entries is still read; each such entry is left out and reported as a [SkippedEntry] in
 * [ZipProvider.skipped], so that a hostile name can never reach a path outside its archive or hide another entry. A
 * file system that opens the archive reports their number, never their names, through
 * [ZipProvider.skippedEntries].
 *
 * @since 1.0.0
 */
public enum class UnsafeEntryReason {
    /**
     * The name of a central directory record that sets the UTF-8 flag is no valid UTF-8.
     *
     * @since 1.0.0
     */
    InvalidEncoding,

    /**
     * The name is longer than [ZipLimits.maxNameLength] UTF-16 code units.
     *
     * @since 1.0.0
     */
    NameTooLong,

    /**
     * A segment of the name is longer than [ZipLimits.maxSegmentLength] UTF-16 code units.
     *
     * @since 1.0.0
     */
    SegmentTooLong,

    /**
     * The name starts with `/` or with a drive such as `C:`.
     *
     * @since 1.0.0
     */
    AbsolutePath,

    /**
     * The name holds a backslash, which Windows reads as a separator.
     *
     * @since 1.0.0
     */
    Backslash,

    /**
     * The name holds a control character: `U+0000` to `U+001F`, `U+007F` or `U+0080` to `U+009F`.
     *
     * @since 1.0.0
     */
    ControlCharacter,

    /**
     * The name holds a character that changes how it is shown without being seen: a control of the bidirectional
     * algorithm such as `U+202E`, a zero-width character such as `U+200B`, a byte order mark or a soft hyphen.
     *
     * @since 1.0.0
     */
    InvisibleCharacter,

    /**
     * A segment of the name is `..`.
     *
     * @since 1.0.0
     */
    ParentReference,

    /**
     * A segment of the name is `.`.
     *
     * @since 1.0.0
     */
    CurrentReference,

    /**
     * The name is empty or holds an empty segment, such as `a//b`.
     *
     * @since 1.0.0
     */
    EmptySegment,

    /**
     * A segment ends with `!`, which would read as the separator between an archive and the entries inside it.
     *
     * @since 1.0.0
     */
    LayerSeparator,

    /**
     * A segment starts with `.katalog-`, the prefix the file system of Katalog reserves for its own files, such as the
     * staged writes of a provider.
     *
     * @since 1.0.0
     */
    ReservedName,

    /**
     * A segment is reserved for a device by Windows, such as `CON`, `NUL.txt` or `COM1`.
     *
     * @since 1.0.0
     */
    WindowsDeviceName,

    /**
     * A segment holds a character Windows refuses in a name, one of `< > : " | ? *`.
     *
     * @since 1.0.0
     */
    WindowsCharacter,

    /**
     * A segment ends with a dot or a space, which Windows strips.
     *
     * @since 1.0.0
     */
    TrailingDotOrSpace,

    /**
     * An earlier entry has the same name.
     *
     * @since 1.0.0
     */
    Duplicate,

    /**
     * An earlier entry has a name of the same Unicode normalization form C but other code points, such as a
     * composed and a decomposed `é`.
     *
     * @since 1.0.0
     */
    NormalizationDuplicate,

    /**
     * An earlier entry has a name that differs only in letter case, which a file system without case would merge.
     *
     * @since 1.0.0
     */
    CaseDuplicate,

    /**
     * The name is used as a file and as a directory, such as a file `a` and an entry `a/b`.
     *
     * @since 1.0.0
     */
    FileDirectoryConflict,
}
